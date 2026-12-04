package com.studymatch.studymatch;

import com.studymatch.studymatch.model.Course;
import com.studymatch.studymatch.model.GroupConfiguration;
import com.studymatch.studymatch.model.RolePreference;
import com.studymatch.studymatch.model.Student;
import com.studymatch.studymatch.model.StudentCurricularUnit;
import com.studymatch.studymatch.model.Teacher;
import com.studymatch.studymatch.repository.CourseRepository;
import com.studymatch.studymatch.repository.CurricularUnitRepository;
import com.studymatch.studymatch.repository.GroupConfigurationRepository;
import com.studymatch.studymatch.repository.RolePreferenceRepository;
import com.studymatch.studymatch.repository.StudentCurricularUnitRepository;
import com.studymatch.studymatch.repository.StudentRepository;
import com.studymatch.studymatch.repository.TeacherRepository;
import com.studymatch.studymatch.repository.UnitEnrollmentRepository;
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
    @Autowired private GroupConfigurationRepository configurationRepository;
    @Autowired private RolePreferenceRepository preferenceRepository;
    @Autowired private PlatformTransactionManager transactionManager;

    private DataSeeder seeder;

    @BeforeEach
    void setUp() {
        seeder = new DataSeeder(courseRepository, unitRepository, teacherRepository, studentRepository,
                studentUnitRepository, unitEnrollmentRepository, configurationRepository, preferenceRepository,
                transactionManager);
    }

    private Long unitId(String code) {
        return unitRepository.findByCodeUnit(code).getIdUnit();
    }

    private GroupConfiguration configurationOf(String code) {
        return configurationRepository.findByCurricularUnitIdUnit(unitId(code)).orElseThrow();
    }

    @Test
    @DisplayName("seed creates courses, units, teachers, 30+ students and a group configuration per unit")
    void seedCreatesData() {
        assertTrue(seeder.seed());

        assertEquals(2, courseRepository.count());
        assertEquals(7, unitRepository.count());
        assertEquals(4, teacherRepository.count());
        assertEquals(DataSeeder.STUDENT_COUNT, studentRepository.count());
        assertTrue(studentRepository.count() >= 30);
        assertEquals(7, configurationRepository.count());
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
                assertTrue(unitEnrollmentRepository.existsByCurricularUnitIdUnitAndStudentNumberAndActiveTrue(
                        enrollment.getCurricularUnit().getIdUnit(), student.getNumberStudent()));
            }
        }
        assertEquals(studentUnitRepository.count(), unitEnrollmentRepository.count());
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
        long studentsInEs = unitEnrollmentRepository.countByCurricularUnitIdUnitAndActiveTrue(unitId("ES"));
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
            assertTrue(unitEnrollmentRepository.existsByCurricularUnitIdUnitAndStudentNumberAndActiveTrue(
                    preference.getIdUnit(), preference.getStudentNumber()));
        }
        for (GroupConfiguration configuration : configurationRepository.findAll()) {
            assertEquals(configuration.getNumberOfStudents(), configuration.getRoles().size());
            assertTrue(unitEnrollmentRepository.countByCurricularUnitIdUnitAndActiveTrue(configuration.getIdUnit())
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
            assertEquals(index <= 31, unitEnrollmentRepository.existsByCurricularUnitIdUnitAndStudentNumberAndActiveTrue(
                    unitId("ES"), student.getNumberStudent()), "ES enrollment of " + student.getNumberStudent());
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
}
