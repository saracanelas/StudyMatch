package com.studymatch.studymatch;

import com.studymatch.studymatch.model.AssignmentStatus;
import com.studymatch.studymatch.model.Course;
import com.studymatch.studymatch.model.Group;
import com.studymatch.studymatch.model.GroupAssignment;
import com.studymatch.studymatch.model.GroupConfiguration;
import com.studymatch.studymatch.model.RolePreference;
import com.studymatch.studymatch.model.Student;
import com.studymatch.studymatch.model.StudentCurricularUnit;
import com.studymatch.studymatch.model.Teacher;
import com.studymatch.studymatch.repository.CourseRepository;
import com.studymatch.studymatch.repository.CurricularUnitRepository;
import com.studymatch.studymatch.repository.GroupAssignmentRepository;
import com.studymatch.studymatch.repository.GroupConfigurationRepository;
import com.studymatch.studymatch.repository.GroupRepository;
import com.studymatch.studymatch.repository.RolePreferenceRepository;
import com.studymatch.studymatch.repository.StudentCurricularUnitRepository;
import com.studymatch.studymatch.repository.StudentRepository;
import com.studymatch.studymatch.repository.TeacherRepository;
import com.studymatch.studymatch.repository.UnitEnrollmentRepository;
import com.studymatch.studymatch.service.AcademicYears;
import com.studymatch.studymatch.service.GradeAverageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.transaction.PlatformTransactionManager;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Runs the seed on the in-memory test database (each test is rolled back at the end).
 */
@DataJpaTest
class DataSeederTest {

    @Autowired private CourseRepository courseRepository;
    @Autowired private CurricularUnitRepository unitRepository;
    @Autowired private TeacherRepository teacherRepository;
    @Autowired private StudentRepository studentRepository;
    @Autowired private StudentCurricularUnitRepository studentUnitRepository;
    @Autowired private UnitEnrollmentRepository unitEnrollmentRepository;
    @Autowired private GroupAssignmentRepository assignmentRepository;
    @Autowired private GroupConfigurationRepository configurationRepository;
    @Autowired private RolePreferenceRepository preferenceRepository;
    @Autowired private GroupRepository groupRepository;
    @Autowired private PlatformTransactionManager transactionManager;

    private DataSeeder seeder;

    @BeforeEach
    void setUp() {
        seeder = new DataSeeder(courseRepository, unitRepository, teacherRepository, studentRepository,
                studentUnitRepository, unitEnrollmentRepository, assignmentRepository, configurationRepository,
                preferenceRepository, groupRepository, transactionManager);
    }

    /** The current academic year, the one of the seeded enrollments and assignments. */
    private static final String YEAR = AcademicYears.current();

    private Long unitId(String code) {
        return unitRepository.findByCodeUnit(code).getIdUnit();
    }

    /** The assignments of a unit in an academic year, oldest first. */
    private List<GroupAssignment> assignmentsOf(String code, String academicYear) {
        return assignmentRepository.findByCurricularUnitIdUnitAndAcademicYearOrderByCreatedAtAscIdAssignmentAsc(
                unitId(code), academicYear);
    }

    /** The configuration of the unit's assignment in the current academic year. */
    private GroupConfiguration configurationOf(String code) {
        return configurationRepository.findByAssignmentIdAssignment(assignmentsOf(code, YEAR).get(0).getIdAssignment())
                .orElseThrow();
    }

    /** True if the student is actively enrolled in the unit in the current academic year. */
    private boolean enrolledThisYear(Long idUnit, String studentNumber) {
        return unitEnrollmentRepository.existsByCurricularUnitIdUnitAndStudentNumberAndAcademicYearAndActiveTrue(
                idUnit, studentNumber, YEAR);
    }

    @Test
    @DisplayName("seed creates courses, units, teachers, 30+ students and a configured assignment per unit")
    void seedCreatesData() {
        assertTrue(seeder.seed());

        assertEquals(2, courseRepository.count());
        assertEquals(7, unitRepository.count());
        assertEquals(4, teacherRepository.count());
        assertEquals(DataSeeder.STUDENT_COUNT, studentRepository.count());
        assertTrue(studentRepository.count() >= 30);
        // One configured assignment per unit this year, plus the archived one of ES last year
        assertEquals(8, assignmentRepository.count());
        assertEquals(8, configurationRepository.count());
        assertEquals(5, courseRepository.findByCodeCourse("LEI").getCurricularUnits().size());
        assertEquals(3, courseRepository.findByCodeCourse("EGI").getCurricularUnits().size());
        assertTrue(teacherRepository.findAll().stream().allMatch(t -> !t.getCurricularUnits().isEmpty()));
        assertTrue(studentRepository.findAll().stream().allMatch(s -> s.getCourse() != null));
    }

    @Test
    @DisplayName("running the seed again inserts nothing")
    void secondRunDoesNothing() {
        seeder.seed();
        long students = studentRepository.count();
        long enrollments = studentUnitRepository.count();
        long preferences = preferenceRepository.count();

        assertFalse(seeder.seed());

        assertEquals(students, studentRepository.count());
        assertEquals(enrollments, studentUnitRepository.count());
        assertEquals(preferences, preferenceRepository.count());
    }

    @Test
    @DisplayName("every student's grade average matches their grades, and both enrollment tables agree")
    void dataIsCoherent() {
        seeder.seed();

        for (Student student : studentRepository.findAll()) {
            List<StudentCurricularUnit> enrollments = studentUnitRepository.findByStudent_IdStudent(student.getIdStudent());
            assertEquals(GradeAverageService.weightedAverage(enrollments), student.getGradeAverage(),
                    "average of " + student.getNumberStudent());
            for (StudentCurricularUnit enrollment : enrollments) {
                assertTrue(enrolledThisYear(enrollment.getCurricularUnit().getIdUnit(), student.getNumberStudent()));
            }
        }
        // This year: one unit enrollment per Student_CU row of this year; last year: the students of the archived
        // ES assignment (the Student_CU rows of last year are the failed grades of the retakes)
        long thisYearRows = studentUnitRepository.findAll().stream()
                .filter(enrollment -> enrollment.getAcademicYear().equals(YEAR)).count();
        assertEquals(thisYearRows + DataSeeder.ARCHIVED_STUDENTS, unitEnrollmentRepository.count());
    }

    @Test
    @DisplayName("some students failed their first unit last year and take it again: their best grade counts")
    void retakesCountTheBestGrade() {
        seeder.seed();

        // Student 7 retakes their first unit
        Student student = studentRepository.findByNumberStudent(DataSeeder.studentNumber(DataSeeder.RETAKE_REMAINDER));
        List<StudentCurricularUnit> enrollments = studentUnitRepository.findByStudent_IdStudent(student.getIdStudent());
        List<StudentCurricularUnit> lastYear = enrollments.stream()
                .filter(enrollment -> !enrollment.getAcademicYear().equals(YEAR)).toList();
        // One enrollment of last year, with the failed grade, in a unit they also have this year
        assertEquals(1, lastYear.size());
        assertEquals(DataSeeder.FAILED_GRADE, lastYear.get(0).getCuGrade());
        assertEquals(AcademicYears.previous(YEAR), lastYear.get(0).getAcademicYear());
        Long unitId = lastYear.get(0).getCurricularUnit().getIdUnit();
        assertTrue(enrollments.stream().anyMatch(enrollment -> enrollment.getAcademicYear().equals(YEAR)
                && enrollment.getCurricularUnit().getIdUnit().equals(unitId)));
        // The stored average counts the unit once, with the best grade (the same as the calculation)
        assertEquals(GradeAverageService.weightedAverage(enrollments), student.getGradeAverage());
        // Cold start students never get a failed grade
        for (int index : DataSeeder.COLD_START_STUDENTS) {
            Student coldStart = studentRepository.findByNumberStudent(DataSeeder.studentNumber(index));
            assertTrue(studentUnitRepository.findByStudent_IdStudent(coldStart.getIdStudent()).stream()
                    .allMatch(enrollment -> enrollment.getCuGrade() == null));
        }
    }

    @Test
    @DisplayName("includes cold-start students and extreme grades")
    void gradeEdgeCases() {
        seeder.seed();

        for (int index : DataSeeder.COLD_START_STUDENTS) {
            Student student = studentRepository.findByNumberStudent(DataSeeder.studentNumber(index));
            assertNull(student.getGradeAverage());
            assertFalse(studentUnitRepository.findByStudent_IdStudent(student.getIdStudent()).isEmpty());
        }
        assertEquals(20.0, studentRepository.findByNumberStudent(DataSeeder.studentNumber(1)).getGradeAverage());
        assertEquals(0.0, studentRepository.findByNumberStudent(DataSeeder.studentNumber(2)).getGradeAverage());
        Set<Double> alternating = studentUnitRepository
                .findByStudent_IdStudent(studentRepository.findByNumberStudent(DataSeeder.studentNumber(3)).getIdStudent())
                .stream().map(StudentCurricularUnit::getCuGrade).collect(Collectors.toSet());
        assertEquals(Set.of(0.0, 20.0), alternating);
    }

    @Test
    @DisplayName("includes students without preferences, a contested role and groups that do not divide evenly")
    void groupEdgeCases() {
        seeder.seed();
        GroupConfiguration es = configurationOf("ES");
        long studentsInEs = unitEnrollmentRepository.countByCurricularUnitIdUnitAndAcademicYearAndActiveTrue(
                unitId("ES"), YEAR);
        List<RolePreference> preferences = preferenceRepository.findByGroupConfigurationIdConfiguration(es.getIdConfiguration());

        assertNotEquals(0, studentsInEs % es.getNumberOfStudents());
        assertTrue(preferences.size() < studentsInEs, "some students have no preferences");

        long contestedPlaces = (studentsInEs + es.getNumberOfStudents() - 1) / es.getNumberOfStudents();
        long wantContested = preferences.stream()
                .filter(p -> p.getRankedRoles().get(0).equals(DataSeeder.CONTESTED_ROLE)).count();
        assertTrue(wantContested > 2 * contestedPlaces);
    }

    @Test
    @DisplayName("every preference ranks each role of its configuration exactly once, for enrolled students only")
    void preferencesAreValid() {
        seeder.seed();

        for (RolePreference preference : preferenceRepository.findAll()) {
            Set<String> roles = Set.copyOf(preference.getGroupConfiguration().getRoles());
            assertEquals(roles.size(), preference.getRankedRoles().size());
            assertEquals(roles, Set.copyOf(preference.getRankedRoles()));
            assertTrue(enrolledThisYear(preference.getIdUnit(), preference.getStudentNumber()));
        }
        for (GroupConfiguration configuration : configurationRepository.findAll()) {
            assertEquals(configuration.getNumberOfStudents(), configuration.getRoles().size());
            // Enough students in the year of the configuration's assignment for one group
            assertTrue(unitEnrollmentRepository.countByCurricularUnitIdUnitAndAcademicYearAndActiveTrue(
                    configuration.getIdUnit(), configuration.getAssignment().getAcademicYear())
                    >= configuration.getNumberOfStudents());
        }
    }

    @Test
    @DisplayName("EGI students 25 to 31 also take ES, a unit outside their course")
    void studentsTakeUnitFromAnotherCourse() {
        seeder.seed();
        Course egi = courseRepository.findByCodeCourse("EGI");
        assertTrue(egi.getCurricularUnits().stream().noneMatch(u -> u.getCodeUnit().equals("ES")));

        for (int index = 25; index <= DataSeeder.STUDENT_COUNT; index++) {
            Student student = studentRepository.findByNumberStudent(DataSeeder.studentNumber(index));
            assertEquals("EGI", student.getCourse().getCodeCourse());
            assertEquals(index <= 31, enrolledThisYear(unitId("ES"), student.getNumberStudent()),
                    "ES enrollment of " + student.getNumberStudent());
        }
    }

    @Test
    @DisplayName("ES is taught by two teachers")
    void unitWithTwoTeachers() {
        seeder.seed();

        long teachersOfEs = teacherRepository.findAll().stream()
                .map(Teacher::getCurricularUnits)
                .filter(units -> units.stream().anyMatch(u -> u.getCodeUnit().equals("ES")))
                .count();
        assertEquals(2, teachersOfEs);
    }

    @Test
    @DisplayName("every unit has an open \"Projeto 1\" this year, created by one of its teachers")
    void currentAssignments() {
        seeder.seed();

        for (String code : List.of("ES", "BD", "PW", "IA", "MD", "GP", "LOG")) {
            // Exactly one assignment this year, open, named "Projeto 1"
            List<GroupAssignment> assignments = assignmentsOf(code, YEAR);
            assertEquals(1, assignments.size(), code);
            GroupAssignment assignment = assignments.get(0);
            assertEquals(DataSeeder.ASSIGNMENT_NAME, assignment.getName());
            assertEquals(AssignmentStatus.OPEN, assignment.getStatus());
            // Created by a teacher who teaches the unit, and no groups formed yet
            assertTrue(assignment.getCreatedBy().getCurricularUnits().stream()
                    .anyMatch(unit -> unit.getCodeUnit().equals(code)), code);
            assertTrue(groupRepository.findByAssignmentIdAssignmentOrderByGroupNumber(assignment.getIdAssignment()).isEmpty());
        }
    }

    @Test
    @DisplayName("ES has an archived assignment last year, with its groups formed with that year's students")
    void archivedAssignmentOfLastYear() {
        seeder.seed();
        String lastYear = AcademicYears.previous(YEAR);

        // Only ES has an assignment last year, and it is archived
        List<GroupAssignment> archived = assignmentsOf(DataSeeder.ARCHIVED_UNIT, lastYear);
        assertEquals(1, archived.size());
        assertEquals(AssignmentStatus.ARCHIVED, archived.get(0).getStatus());
        assertTrue(assignmentsOf("BD", lastYear).isEmpty());

        // 16 students in groups of 4 (the ES group size): 4 full groups, numbered 1 to 4
        List<Group> groups = groupRepository.findByAssignmentIdAssignmentOrderByGroupNumber(archived.get(0).getIdAssignment());
        assertEquals(List.of(1, 2, 3, 4), groups.stream().map(Group::getGroupNumber).toList());
        assertTrue(groups.stream().allMatch(group -> group.getMembers().size() == 4));
        // Every member was enrolled in ES that year, and has the role of their place
        for (Group group : groups) {
            group.getMembers().forEach(member -> {
                assertTrue(unitEnrollmentRepository.existsByCurricularUnitIdUnitAndStudentNumberAndAcademicYearAndActiveTrue(
                        unitId("ES"), member.getStudentNumber(), lastYear), member.getStudentNumber());
                assertNotNull(member.getRole());
            });
        }
    }
}
