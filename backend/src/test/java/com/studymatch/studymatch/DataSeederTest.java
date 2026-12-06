package com.studymatch.studymatch;

import com.studymatch.studymatch.model.AssignmentStatus;
import com.studymatch.studymatch.model.Course;
import com.studymatch.studymatch.model.Group;
import com.studymatch.studymatch.model.GroupAssignment;
import com.studymatch.studymatch.model.GroupConfiguration;
import com.studymatch.studymatch.model.QuizResult;
import com.studymatch.studymatch.model.QuizRole;
import com.studymatch.studymatch.model.RolePreference;
import com.studymatch.studymatch.model.Student;
import com.studymatch.studymatch.model.StudentCurricularUnit;
import com.studymatch.studymatch.model.StudentGroup;
import com.studymatch.studymatch.model.Teacher;
import com.studymatch.studymatch.model.UnitEnrollment;
import com.studymatch.studymatch.repository.CourseRepository;
import com.studymatch.studymatch.repository.CurricularUnitRepository;
import com.studymatch.studymatch.repository.GroupAssignmentRepository;
import com.studymatch.studymatch.repository.GroupConfigurationRepository;
import com.studymatch.studymatch.repository.GroupRepository;
import com.studymatch.studymatch.repository.NotificationRepository;
import com.studymatch.studymatch.repository.QuizResultRepository;
import com.studymatch.studymatch.repository.RolePreferenceRepository;
import com.studymatch.studymatch.repository.StudentCurricularUnitRepository;
import com.studymatch.studymatch.repository.StudentRepository;
import com.studymatch.studymatch.repository.TeacherRepository;
import com.studymatch.studymatch.repository.UnitEnrollmentRepository;
import com.studymatch.studymatch.service.AcademicYears;
import com.studymatch.studymatch.service.AuthService;
import com.studymatch.studymatch.service.ColdStartDistributionService;
import com.studymatch.studymatch.service.EnrollmentService;
import com.studymatch.studymatch.service.GradeAverageService;
import com.studymatch.studymatch.service.GroupConfigurationService;
import com.studymatch.studymatch.service.GroupService;
import com.studymatch.studymatch.service.QuizService;
import com.studymatch.studymatch.service.RoleDistributionService;
import com.studymatch.studymatch.service.StudentService;
import com.studymatch.studymatch.service.TeacherService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Runs the seed on the in-memory test database, with the real services (each test is rolled back at the end).
 * The tests follow the acceptance criteria of issue #121.
 */
@SpringBootTest
@Transactional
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
    @Autowired private QuizResultRepository quizResultRepository;
    @Autowired private NotificationRepository notificationRepository;
    @Autowired private GroupConfigurationService configurationService;
    @Autowired private GroupService groupService;
    @Autowired private RoleDistributionService roleDistributionService;
    @Autowired private ColdStartDistributionService coldStartDistributionService;
    @Autowired private EnrollmentService enrollmentService;
    @Autowired private StudentService studentService;
    @Autowired private TeacherService teacherService;
    @Autowired private AuthService authService;
    @Autowired private PlatformTransactionManager transactionManager;

    private DataSeeder seeder;

    /** The current academic year and the previous one, of the seeded enrollments and assignments. */
    private static final String YEAR = AcademicYears.current();
    private static final String LAST_YEAR = AcademicYears.previous(YEAR);

    @BeforeEach
    void setUp() {
        seeder = new DataSeeder(courseRepository, unitRepository, teacherRepository, studentRepository,
                studentUnitRepository, unitEnrollmentRepository, assignmentRepository, configurationRepository,
                preferenceRepository, groupRepository, quizResultRepository, configurationService, groupService,
                roleDistributionService, coldStartDistributionService, enrollmentService, studentService,
                teacherService, transactionManager);
    }

    private Long unitId(String code) {
        return unitRepository.findByCodeUnit(code).getIdUnit();
    }

    private Student student(int index) {
        return studentRepository.findByNumberStudent(DataSeeder.studentNumber(index));
    }

    /** The assignment of a unit in an academic year with the given name. */
    private GroupAssignment assignment(String code, String academicYear, String name) {
        return assignmentRepository.findByCurricularUnitIdUnitAndAcademicYearOrderByCreatedAtAscIdAssignmentAsc(
                        unitId(code), academicYear).stream()
                .filter(assignment -> assignment.getName().equals(name))
                .findFirst().orElseThrow(() -> new AssertionError(code + " has no " + name + " in " + academicYear));
    }

    private GroupConfiguration configurationOf(GroupAssignment assignment) {
        return configurationRepository.findByAssignmentIdAssignment(assignment.getIdAssignment()).orElseThrow();
    }

    private List<Group> groupsOf(GroupAssignment assignment) {
        return groupRepository.findByAssignmentIdAssignmentOrderByGroupNumber(assignment.getIdAssignment());
    }

    /** The enrollment of the student in the unit in the academic year (active or not), or null. */
    private UnitEnrollment unitEnrollment(String code, int index, String academicYear) {
        return unitEnrollmentRepository.findByCurricularUnitIdUnitAndStudentNumberAndAcademicYear(
                unitId(code), DataSeeder.studentNumber(index), academicYear).orElse(null);
    }

    /** The grade of the student in the unit in the academic year (fails if there is no such enrollment). */
    private Double grade(int index, String code, String academicYear) {
        return studentUnitRepository.findByStudent_IdStudent(student(index).getIdStudent()).stream()
                .filter(e -> e.getCurricularUnit().getCodeUnit().equals(code) && e.getAcademicYear().equals(academicYear))
                .findFirst().orElseThrow(() -> new AssertionError(index + " has no " + code + " in " + academicYear))
                .getCuGrade();
    }

    private static Set<String> codesOf(Teacher teacher) {
        return teacher.getCurricularUnits().stream().map(unit -> unit.getCodeUnit()).collect(Collectors.toSet());
    }

    @Test
    @DisplayName("seed creates 4 courses, 16 units (some shared), 9 teachers and 120 students, each with a course")
    void seedCreatesData() {
        // An empty database: the seed runs
        assertTrue(seeder.seed());

        // The totals of the issue
        assertEquals(4, courseRepository.count());
        assertEquals(16, unitRepository.count());
        assertEquals(9, teacherRepository.count());
        assertEquals(DataSeeder.STUDENT_COUNT, studentRepository.count());
        // The units of each course, with DCOM shared by Gestão and Direito
        assertEquals(6, courseRepository.findByCodeCourse("LEI").getCurricularUnits().size());
        assertEquals(5, courseRepository.findByCodeCourse("EGI").getCurricularUnits().size());
        assertEquals(6, courseRepository.findByCodeCourse("LG").getCurricularUnits().size());
        assertEquals(4, courseRepository.findByCodeCourse("LD").getCurricularUnits().size());
        for (String course : List.of("LG", "LD")) {
            assertTrue(courseRepository.findByCodeCourse(course).getCurricularUnits().stream()
                    .anyMatch(unit -> unit.getCodeUnit().equals("DCOM")), course);
        }
        // Every student has a course, and around 30 per course
        assertTrue(studentRepository.findAll().stream().allMatch(s -> s.getCourse() != null));
        for (String course : List.of("LEI", "EGI", "LG", "LD")) {
            long students = studentRepository.findAll().stream()
                    .filter(s -> s.getCourse().getCodeCourse().equals(course)).count();
            assertTrue(students >= 28 && students <= 32, course + ": " + students);
        }
    }

    @Test
    @DisplayName("the 4 original teachers and students 1 to 34 keep their e-mails and log in with the seed password")
    void originalAccountsAreKept() {
        seeder.seed();

        // The 4 teachers of the old seed, with the same units, log in
        assertEquals(Set.of("ES", "GP"), codesOf(teacherRepository.findByEmailTeacher("ana.ribeiro@studymatch.pt")));
        assertEquals(Set.of("BD", "LOG"), codesOf(teacherRepository.findByEmailTeacher("bruno.costa@studymatch.pt")));
        assertEquals(Set.of("PW", "ES"), codesOf(teacherRepository.findByEmailTeacher("carla.mendes@studymatch.pt")));
        assertEquals(Set.of("IA", "MD"), codesOf(teacherRepository.findByEmailTeacher("diogo.faria@studymatch.pt")));
        for (String email : List.of("ana.ribeiro@studymatch.pt", "bruno.costa@studymatch.pt",
                "carla.mendes@studymatch.pt", "diogo.faria@studymatch.pt")) {
            assertTrue(authService.login(email, DataSeeder.SEED_PASSWORD).isPresent(), email);
        }
        // Students a2026001 to a2026034 log in too
        for (int index = 1; index <= 34; index++) {
            String email = "a" + DataSeeder.studentNumber(index) + "@alunos.studymatch.pt";
            assertTrue(authService.login(email, DataSeeder.SEED_PASSWORD).isPresent(), email);
        }
    }

    @Test
    @DisplayName("running the seed again inserts nothing")
    void secondRunDoesNothing() {
        // First run, and what it left
        seeder.seed();
        long students = studentRepository.count();
        long enrollments = studentUnitRepository.count();
        long preferences = preferenceRepository.count();

        // The second run sees the first student and does nothing
        assertFalse(seeder.seed());
        assertEquals(students, studentRepository.count());
        assertEquals(enrollments, studentUnitRepository.count());
        assertEquals(preferences, preferenceRepository.count());
    }

    @Test
    @DisplayName("every student's stored average is the ECTS-weighted average of their best grade in each unit")
    void averagesAreCoherent() {
        seeder.seed();

        for (Student student : studentRepository.findAll()) {
            // The calculation of the platform over the grades of both years
            List<StudentCurricularUnit> grades = studentUnitRepository.findByStudent_IdStudent(student.getIdStudent());
            assertEquals(GradeAverageService.weightedAverage(grades), student.getGradeAverage(),
                    "average of " + student.getNumberStudent());
            // Every grade has the enrollment of the same unit and year in the groups table
            for (StudentCurricularUnit grade : grades) {
                assertTrue(unitEnrollmentRepository.findByCurricularUnitIdUnitAndStudentNumberAndAcademicYear(
                        grade.getCurricularUnit().getIdUnit(), student.getNumberStudent(), grade.getAcademicYear())
                        .isPresent(), student.getNumberStudent() + " " + grade.getCurricularUnit().getCodeUnit());
            }
        }
    }

    @Test
    @DisplayName("about 85% answered the quiz, cold start students included, with varied profiles and some ties")
    void quizAnswers() {
        seeder.seed();
        List<QuizResult> results = quizResultRepository.findAll();

        // Between 80% and 90% of the students, each with the 18 answers
        assertTrue(results.size() >= 96 && results.size() <= 108, "quiz results: " + results.size());
        assertTrue(results.stream().allMatch(r -> r.getAnswers().size() == QuizService.QUESTION_COUNT));
        // Every 7th student has no quiz, so they appear as "sem quiz"
        assertTrue(quizResultRepository.findByStudent_IdStudent(student(DataSeeder.NO_QUIZ_EVERY).getIdStudent()).isEmpty());
        // The cold start students (no grades) did answer it
        for (int index : DataSeeder.COLD_START_STUDENTS) {
            assertTrue(quizResultRepository.findByStudent_IdStudent(student(index).getIdStudent()).isPresent(), "" + index);
        }
        // All five profiles are dominant for someone
        Set<QuizRole> dominant = results.stream()
                .flatMap(r -> QuizService.dominantRoles(QuizService.scoresOf(r.getAnswers())).stream())
                .collect(Collectors.toSet());
        assertEquals(Set.of(QuizRole.values()), dominant);
    }

    @Test
    @DisplayName("the quiz answers have 18 answers, a dominant profile that rotates and a tie every 11th student")
    void quizAnswersShape() {
        // Student 1 and student 2 have different dominant profiles, each alone
        List<QuizRole> first = DataSeeder.quizAnswers(1);
        assertEquals(QuizService.QUESTION_COUNT, first.size());
        assertEquals(List.of(QuizRole.values()[1]), QuizService.dominantRoles(QuizService.scoresOf(first)));
        assertEquals(List.of(QuizRole.values()[2]), QuizService.dominantRoles(QuizService.scoresOf(DataSeeder.quizAnswers(2))));
        // Students 11 and 22: two profiles tie with 6 answers each
        assertEquals(2, QuizService.dominantRoles(QuizService.scoresOf(DataSeeder.quizAnswers(DataSeeder.TIED_QUIZ_EVERY))).size());
        assertEquals(2, QuizService.dominantRoles(QuizService.scoresOf(DataSeeder.quizAnswers(22))).size());
        // Every answer is one of the profiles
        assertTrue(Arrays.asList(QuizRole.values()).containsAll(first));
    }

    @Test
    @DisplayName("keeps the extreme cases: no grades (cold start), only 20s, only 0s and alternating")
    void gradeEdgeCases() {
        seeder.seed();

        // Cold start students: enrolled, but no grade and no average
        for (int index : DataSeeder.COLD_START_STUDENTS) {
            assertNull(student(index).getGradeAverage(), "" + index);
            assertTrue(studentUnitRepository.findByStudent_IdStudent(student(index).getIdStudent()).stream()
                    .allMatch(e -> e.getCuGrade() == null));
        }
        // Student 1 only 20s, student 2 only 0s, student 3 alternates
        assertEquals(20.0, student(1).getGradeAverage());
        assertEquals(0.0, student(2).getGradeAverage());
        Set<Double> alternating = studentUnitRepository.findByStudent_IdStudent(student(3).getIdStudent()).stream()
                .map(StudentCurricularUnit::getCuGrade).collect(Collectors.toSet());
        assertEquals(Set.of(0.0, 20.0), alternating);
    }

    @Test
    @DisplayName("repeated units: the best grade counts, whether it is this year's or last year's")
    void repeatedUnitsCountTheBestGrade() {
        seeder.seed();

        // Student 7 failed ES with 7 last year and has a better grade this year: this year's counts
        assertEquals(DataSeeder.FAILED_GRADE, grade(7, "ES", LAST_YEAR));
        assertTrue(grade(7, "ES", YEAR) > DataSeeder.FAILED_GRADE);
        // Student 46 passed CONT with 12, retook it and got 10: the 12 still counts
        assertEquals(12.0, grade(DataSeeder.WORSE_STUDENT, "CONT", LAST_YEAR));
        assertEquals(10.0, grade(DataSeeder.WORSE_STUDENT, "CONT", YEAR));
        // Student 75 failed DC with 8 and is enrolled again without a grade yet: the 8 counts
        assertEquals(8.0, grade(DataSeeder.PENDING_STUDENT, "DC", LAST_YEAR));
        assertNull(grade(DataSeeder.PENDING_STUDENT, "DC", YEAR));
        // For the three, the repeated unit appears once among the grades that count, with the best grade
        assertTrue(bestGrades(7).contains(grade(7, "ES", YEAR)));
        assertTrue(bestGrades(DataSeeder.WORSE_STUDENT).contains(12.0));
        assertTrue(bestGrades(DataSeeder.PENDING_STUDENT).contains(8.0));
        // Student 5 passed ES last year, so they are enrolled in it last year but not this year
        assertNotNull(unitEnrollment("ES", 5, LAST_YEAR));
        assertNull(unitEnrollment("ES", 5, YEAR));
    }

    /** The grades that count for the student's average (the best of each unit). */
    private List<Double> bestGrades(int index) {
        List<StudentCurricularUnit> best = GradeAverageService.bestPerUnit(
                studentUnitRepository.findByStudent_IdStudent(student(index).getIdStudent()));
        assertEquals(best.size(), best.stream().map(e -> e.getCurricularUnit().getCodeUnit()).distinct().count());
        return best.stream().map(StudentCurricularUnit::getCuGrade).toList();
    }

    @Test
    @DisplayName("this year every unit has \"Projeto 1\" with preferences; BD, GP and DCIV already have the groups")
    void currentAssignments() {
        seeder.seed();

        for (Course course : courseRepository.findAll()) {
            course.getCurricularUnits().forEach(unit -> {
                String code = unit.getCodeUnit();
                GroupAssignment first = assignment(code, YEAR, DataSeeder.FIRST_ASSIGNMENT);
                // Configured in roles mode, with preferences, created by a teacher of the unit
                GroupConfiguration configuration = configurationOf(first);
                assertFalse(configuration.isColdStart(), code);
                assertFalse(preferenceRepository.findByGroupConfigurationIdConfiguration(
                        configuration.getIdConfiguration()).isEmpty(), code);
                assertTrue(codesOf(first.getCreatedBy()).contains(code), code);
                // Groups formed only where the seed formed them
                boolean formed = DataSeeder.GROUPS_FORMED_UNITS.contains(code);
                assertEquals(formed ? AssignmentStatus.GROUPS_FORMED : AssignmentStatus.OPEN, first.getStatus(), code);
                assertEquals(formed, !groupsOf(first).isEmpty(), code);
            });
        }
        // Creating the configurations notified the students (e.g. student 4 about BD)
        assertTrue(notificationRepository.findByStudentNumberOrderByCreatedAtDescIdNotificationDesc(
                DataSeeder.studentNumber(4)).stream().anyMatch(n -> n.getMessage().contains("BD")));
    }

    @Test
    @DisplayName("in GP, \"Projeto 1\" (groups of 3) and \"Projeto 2\" (groups of 2) have different groups")
    void twoAssignmentsGiveDifferentGroups() {
        seeder.seed();
        GroupAssignment first = assignment("GP", YEAR, DataSeeder.FIRST_ASSIGNMENT);
        GroupAssignment second = assignment("GP", YEAR, DataSeeder.SECOND_ASSIGNMENT);

        // Different sizes in the configurations
        assertEquals(3, configurationOf(first).getNumberOfStudents());
        assertEquals(2, configurationOf(second).getNumberOfStudents());
        // Both have their groups, and no group of one is a group of the other
        Set<Set<String>> firstGroups = memberSets(groupsOf(first));
        Set<Set<String>> secondGroups = memberSets(groupsOf(second));
        assertFalse(firstGroups.isEmpty());
        assertFalse(secondGroups.isEmpty());
        assertTrue(firstGroups.stream().noneMatch(secondGroups::contains));
        // ES also has a "Projeto 2", still open
        assertEquals(AssignmentStatus.OPEN, assignment("ES", YEAR, DataSeeder.SECOND_ASSIGNMENT).getStatus());
    }

    private static Set<Set<String>> memberSets(List<Group> groups) {
        return groups.stream()
                .map(group -> group.getMembers().stream().map(StudentGroup::getStudentNumber).collect(Collectors.toSet()))
                .collect(Collectors.toSet());
    }

    @Test
    @DisplayName("cold start can be tried without filling the quiz: EST has its groups, IO can be previewed")
    void coldStartAssignments() {
        seeder.seed();

        for (String code : DataSeeder.COLD_START_UNITS.keySet()) {
            // A cold start assignment with the size of the seed
            GroupAssignment coldStart = assignment(code, YEAR, DataSeeder.COLD_START_ASSIGNMENT);
            assertTrue(configurationOf(coldStart).isColdStart(), code);
            assertEquals(DataSeeder.COLD_START_UNITS.get(code), configurationOf(coldStart).getNumberOfStudents());
        }
        // EST: groups formed from the quiz profiles
        GroupAssignment est = assignment("EST", YEAR, DataSeeder.COLD_START_ASSIGNMENT);
        assertEquals(AssignmentStatus.GROUPS_FORMED, est.getStatus());
        assertFalse(groupsOf(est).isEmpty());
        // IO: the teacher's preview forms groups straight away, with the seeded quiz answers
        GroupAssignment io = assignment("IO", YEAR, DataSeeder.COLD_START_ASSIGNMENT);
        assertFalse(coldStartDistributionService.getDistribution(io.getIdAssignment()).groups().isEmpty());
    }

    @Test
    @DisplayName("last year ES, LOG, CONT and DC have an archived \"Projeto 1\" with groups (DC in cold start)")
    void archivedAssignments() {
        seeder.seed();

        for (String code : DataSeeder.ARCHIVED_UNITS) {
            // Archived, configured and with its groups
            GroupAssignment archived = assignment(code, LAST_YEAR, DataSeeder.FIRST_ASSIGNMENT);
            assertEquals(AssignmentStatus.ARCHIVED, archived.getStatus(), code);
            assertEquals(code.equals(DataSeeder.ARCHIVED_COLD_START_UNIT), configurationOf(archived).isColdStart(), code);
            List<Group> groups = groupsOf(archived);
            assertFalse(groups.isEmpty(), code);
            // Every member was enrolled that year. In cold start the role is the quiz profile, so only students
            // without the quiz have none; with roles only a student left over (at most one per group, when the
            // students do not divide evenly) has none
            boolean coldStart = configurationOf(archived).isColdStart();
            for (Group group : groups) {
                for (StudentGroup member : group.getMembers()) {
                    assertTrue(unitEnrollmentRepository.findByCurricularUnitIdUnitAndStudentNumberAndAcademicYear(
                            unitId(code), member.getStudentNumber(), LAST_YEAR).isPresent());
                    if (coldStart) {
                        boolean answeredQuiz = quizResultRepository.findByStudent_IdStudent(
                                studentRepository.findByNumberStudent(member.getStudentNumber()).getIdStudent()).isPresent();
                        assertEquals(answeredQuiz, member.getRole() != null, code + " " + member.getStudentNumber());
                    }
                }
                if (!coldStart) {
                    long withoutRole = group.getMembers().stream().filter(member -> member.getRole() == null).count();
                    assertTrue(withoutRole <= 1, code + " group " + group.getGroupNumber());
                }
            }
        }
        // Some students of last year's groups are not enrolled this year (they passed): student 5 in ES
        assertNull(unitEnrollment("ES", 5, YEAR));
        // Units without history have no assignment last year
        assertTrue(assignmentRepository.findByCurricularUnitIdUnitAndAcademicYearOrderByCreatedAtAscIdAssignmentAsc(
                unitId("BD"), LAST_YEAR).isEmpty());
    }

    @Test
    @DisplayName("the deactivated teacher and student cannot log in; the teacher has no units, the student no unit this year")
    void deactivatedAccounts() {
        seeder.seed();

        // The teacher: inactive, without units, refused at login
        Teacher teacher = teacherRepository.findByEmailTeacher(DataSeeder.INACTIVE_TEACHER_EMAIL);
        assertFalse(teacher.isActive());
        assertTrue(teacher.getCurricularUnits().isEmpty());
        ResponseStatusException teacherLogin = assertThrows(ResponseStatusException.class,
                () -> authService.login(DataSeeder.INACTIVE_TEACHER_EMAIL, DataSeeder.SEED_PASSWORD));
        assertEquals(HttpStatus.FORBIDDEN, teacherLogin.getStatusCode());
        // MKT, which they taught, is still taught by Filipe Nogueira
        assertTrue(codesOf(teacherRepository.findByEmailTeacher("filipe.nogueira@studymatch.pt")).contains("MKT"));

        // The student: inactive, no active enrollment this year, refused at login
        Student student = student(DataSeeder.INACTIVE_STUDENT);
        assertFalse(student.isActive());
        assertTrue(unitEnrollmentRepository.findByStudentNumberAndAcademicYearAndActiveTrue(
                student.getNumberStudent(), YEAR).isEmpty());
        ResponseStatusException studentLogin = assertThrows(ResponseStatusException.class,
                () -> authService.login(student.getEmailStudent(), DataSeeder.SEED_PASSWORD));
        assertEquals(HttpStatus.FORBIDDEN, studentLogin.getStatusCode());
    }

    @Test
    @DisplayName("students removed from BD (after its groups) and PW have inactive enrollments and group places")
    void removedFromUnit() {
        seeder.seed();

        DataSeeder.REMOVED_FROM_UNIT.forEach((code, indexes) -> indexes.forEach(index -> {
            // The enrollment of this year is kept, but inactive
            UnitEnrollment enrollment = unitEnrollment(code, index, YEAR);
            assertNotNull(enrollment, code + " " + index);
            assertFalse(enrollment.isActive(), code + " " + index);
        }));
        // In BD, whose groups were already formed, their places in the groups became inactive
        GroupAssignment bd = assignment("BD", YEAR, DataSeeder.FIRST_ASSIGNMENT);
        for (int index : DataSeeder.REMOVED_FROM_UNIT.get("BD")) {
            String number = DataSeeder.studentNumber(index);
            List<StudentGroup> places = groupsOf(bd).stream().flatMap(group -> group.getMembers().stream())
                    .filter(member -> member.getStudentNumber().equals(number)).toList();
            assertEquals(1, places.size(), number);
            assertFalse(places.get(0).isActive(), number);
        }
    }

    @Test
    @DisplayName("every preference ranks each role of its configuration once, for students of the assignment's year")
    void preferencesAreValid() {
        seeder.seed();

        for (RolePreference preference : preferenceRepository.findAll()) {
            // Each role of the configuration exactly once
            Set<String> roles = Set.copyOf(preference.getGroupConfiguration().getRoles());
            assertEquals(roles.size(), preference.getRankedRoles().size());
            assertEquals(roles, Set.copyOf(preference.getRankedRoles()));
            // From a student enrolled in the unit in the assignment's year (maybe removed later)
            String year = preference.getGroupConfiguration().getAssignment().getAcademicYear();
            assertTrue(unitEnrollmentRepository.findByCurricularUnitIdUnitAndStudentNumberAndAcademicYear(
                    preference.getIdUnit(), preference.getStudentNumber(), year).isPresent());
        }
    }

    @Test
    @DisplayName("ES has a contested role, students without preferences and groups that do not divide evenly")
    void groupEdgeCases() {
        seeder.seed();
        GroupConfiguration es = configurationOf(assignment("ES", YEAR, DataSeeder.FIRST_ASSIGNMENT));
        long studentsInEs = unitEnrollmentRepository.countByCurricularUnitIdUnitAndAcademicYearAndActiveTrue(
                unitId("ES"), YEAR);
        List<RolePreference> preferences = preferenceRepository.findByGroupConfigurationIdConfiguration(es.getIdConfiguration());

        // The students do not divide evenly into groups, and some have no preferences
        assertNotEquals(0, studentsInEs % es.getNumberOfStudents());
        assertTrue(preferences.size() < studentsInEs, "some students have no preferences");
        // Far more students put "Líder" first than there are "Líder" places (one per group)
        long contestedPlaces = (studentsInEs + es.getNumberOfStudents() - 1) / es.getNumberOfStudents();
        long wantContested = preferences.stream()
                .filter(p -> p.getRankedRoles().get(0).equals(DataSeeder.CONTESTED_ROLE)).count();
        assertTrue(wantContested > 2 * contestedPlaces);
    }

    @Test
    @DisplayName("students take units of another course: EGI 25-31 take ES and Direito 65-70 take ECO")
    void studentsTakeUnitsFromAnotherCourse() {
        seeder.seed();

        // ES is not an EGI unit and ECO is not a Direito unit
        assertTrue(courseRepository.findByCodeCourse("EGI").getCurricularUnits().stream()
                .noneMatch(u -> u.getCodeUnit().equals("ES")));
        assertTrue(courseRepository.findByCodeCourse("LD").getCurricularUnits().stream()
                .noneMatch(u -> u.getCodeUnit().equals("ECO")));
        // ...but those students are enrolled in them (this year or, having passed ES, last year)
        for (int index = 25; index <= 31; index++) {
            assertTrue(unitEnrollment("ES", index, YEAR) != null || unitEnrollment("ES", index, LAST_YEAR) != null);
        }
        for (int index = 65; index <= 70; index++) {
            assertNotNull(unitEnrollment("ECO", index, YEAR), "" + index);
        }
    }
}
