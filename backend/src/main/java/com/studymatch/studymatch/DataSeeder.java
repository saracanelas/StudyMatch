package com.studymatch.studymatch;

import com.studymatch.studymatch.dto.GroupConfigurationRequest;
import com.studymatch.studymatch.dto.RoleDistributionResponse.GroupSummary;
import com.studymatch.studymatch.dto.RoleDistributionResponse.Member;
import com.studymatch.studymatch.model.AssignmentStatus;
import com.studymatch.studymatch.model.Course;
import com.studymatch.studymatch.model.CurricularUnit;
import com.studymatch.studymatch.model.Group;
import com.studymatch.studymatch.model.GroupAssignment;
import com.studymatch.studymatch.model.GroupConfiguration;
import com.studymatch.studymatch.model.GroupFormationMode;
import com.studymatch.studymatch.model.QuizResult;
import com.studymatch.studymatch.model.QuizRole;
import com.studymatch.studymatch.model.RolePreference;
import com.studymatch.studymatch.model.Student;
import com.studymatch.studymatch.model.StudentCurricularUnit;
import com.studymatch.studymatch.model.Teacher;
import com.studymatch.studymatch.model.UnitEnrollment;
import com.studymatch.studymatch.repository.CourseRepository;
import com.studymatch.studymatch.repository.CurricularUnitRepository;
import com.studymatch.studymatch.repository.GroupAssignmentRepository;
import com.studymatch.studymatch.repository.GroupConfigurationRepository;
import com.studymatch.studymatch.repository.GroupRepository;
import com.studymatch.studymatch.repository.QuizResultRepository;
import com.studymatch.studymatch.repository.RolePreferenceRepository;
import com.studymatch.studymatch.repository.StudentCurricularUnitRepository;
import com.studymatch.studymatch.repository.StudentRepository;
import com.studymatch.studymatch.repository.TeacherRepository;
import com.studymatch.studymatch.repository.UnitEnrollmentRepository;
import com.studymatch.studymatch.service.AcademicYears;
import com.studymatch.studymatch.service.ColdStartDistributionService;
import com.studymatch.studymatch.service.EnrollmentService;
import com.studymatch.studymatch.service.GradeAverageService;
import com.studymatch.studymatch.service.GroupConfigurationService;
import com.studymatch.studymatch.service.GroupService;
import com.studymatch.studymatch.service.RoleDistributionService;
import com.studymatch.studymatch.service.StudentService;
import com.studymatch.studymatch.service.TeacherService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * Fills an empty development database with demonstration data (issue #121), from which the demonstration dump is
 * generated: 4 courses, 16 curricular units (some shared between courses), 9 teachers (one deactivated),
 * 120 students (one deactivated), quiz answers, grades of two academic years, group assignments of the current
 * year (open, cold start, a second one with another group size, some with the groups formed) and archived
 * assignments of the previous year with their groups.
 *
 * The bean only exists with the Spring profile {@code dev}, so it never runs in the tests or in production.
 * Everything goes in one transaction, and only if the first seeded student is not there yet, so restarting
 * the application does not duplicate anything. The configurations and the groups of the current year are created
 * through the services, so they are exactly what the teacher's pages would create, notifications included.
 *
 * The data deliberately includes the cases worth trying by hand:
 * <ul>
 *     <li>students with no grades yet (cold start): {@link #COLD_START_STUDENTS}, who did answer the quiz;</li>
 *     <li>extreme grades: student 1 has only 20s, student 2 only 0s and student 3 alternates between the two;</li>
 *     <li>students who never answered the quiz (every {@link #NO_QUIZ_EVERY}th) and quiz profiles with a tie
 *     (every {@link #TIED_QUIZ_EVERY}th);</li>
 *     <li>students without role preferences: every {@link #NO_PREFERENCE_EVERY}th;</li>
 *     <li>a role far more students want than there are places for: {@link #CONTESTED_ROLE} in ES;</li>
 *     <li>units whose number of students does not divide evenly by the group size;</li>
 *     <li>students taking units of another course: EGI students 25 to 31 take ES (LEI) and Direito students
 *     65 to 70 take ECO (Gestão);</li>
 *     <li>repeated units: see {@link #ARCHIVED_UNITS};</li>
 *     <li>a deactivated teacher ({@link #INACTIVE_TEACHER_EMAIL}), a deactivated student
 *     ({@link #INACTIVE_STUDENT}) and students removed from a unit ({@link #REMOVED_FROM_UNIT}).</li>
 * </ul>
 */
@Component
@Profile("dev")
public class DataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);

    /** How many students are seeded; their numbers run from 2026001 to 2026120. */
    static final int STUDENT_COUNT = 120;
    /** Number of the first seeded student: if it is already in the database, the seed has run before. */
    static final String MARKER_STUDENT_NUMBER = studentNumber(1);
    /** Students enrolled in their units but with no grade at all (cold start); they all answered the quiz. */
    static final Set<Integer> COLD_START_STUDENTS = Set.of(22, 23, 34, 50, 80);
    /** Students whose index is a multiple of this one never ranked the roles, so they have no preferences. */
    static final int NO_PREFERENCE_EVERY = 5;
    /** Students whose index is a multiple of this one never answered the quiz (about 14%). */
    static final int NO_QUIZ_EVERY = 7;
    /** Students whose index is a multiple of this one have two quiz profiles with the same score. */
    static final int TIED_QUIZ_EVERY = 11;
    /** The role most ES students put first, far more than the groups have room for. */
    static final String CONTESTED_ROLE = "Líder";
    static final String SEED_PASSWORD = "Passwordteste123";

    /** Name of the assignment every unit has in the current academic year (and the archived ones had). */
    static final String FIRST_ASSIGNMENT = "Projeto 1";
    /** Name of the second assignment, with another group size, of {@link #SECOND_ASSIGNMENTS}. */
    static final String SECOND_ASSIGNMENT = "Projeto 2";
    /** Name of the cold start assignment of {@link #COLD_START_UNITS}. */
    static final String COLD_START_ASSIGNMENT = "Trabalho de arranque";

    /** Units whose "Projeto 1" of this year already has its groups formed. */
    static final List<String> GROUPS_FORMED_UNITS = List.of("BD", "GP", "DCIV");
    /** Units with a cold start assignment this year, with its group size; EST already has the groups formed. */
    static final Map<String, Integer> COLD_START_UNITS = orderedMap("EST", 3, "IO", 3, "MKT", 4, "DP", 2);
    static final String COLD_START_FORMED_UNIT = "EST";
    /**
     * Units with a "Projeto 2" this year, with other roles and group size than "Projeto 1". In GP both have their
     * groups formed, so the two assignments of the same students give different groups.
     */
    static final Map<String, List<String>> SECOND_ASSIGNMENTS = orderedMap(
            "ES", List.of("Programador", "Tester"),
            "GP", List.of("Gestor", "Analista"));
    static final String SECOND_FORMED_UNIT = "GP";

    /**
     * Units with history in the previous academic year: an archived "Projeto 1" with its groups formed (in cold
     * start mode in {@link #ARCHIVED_COLD_START_UNIT}), with the students who took the unit that year:
     * <ul>
     *     <li>every 4th student (index % 4 == 1) passed it last year, so they are not enrolled in it this year;</li>
     *     <li>students 7, 17, 27… (index % 10 == 7) failed it with {@link #FAILED_GRADE} and take it again,
     *     with a better grade this year;</li>
     *     <li>{@link #WORSE_STUDENT} passed CONT with 12 and takes it again to improve, but gets 10: the 12 counts;</li>
     *     <li>{@link #PENDING_STUDENT} failed DC with 8 and takes it again, still without a grade: the 8 counts.</li>
     * </ul>
     * Cold start students have no history.
     */
    static final List<String> ARCHIVED_UNITS = List.of("ES", "LOG", "CONT", "DC");
    static final String ARCHIVED_COLD_START_UNIT = "DC";
    static final double FAILED_GRADE = 7.0;
    static final int WORSE_STUDENT = 46;
    static final int PENDING_STUDENT = 75;

    /** The deactivated student: they cannot log in and were removed from their units of this year. */
    static final int INACTIVE_STUDENT = 119;
    /** The deactivated teacher: they cannot log in and have no units. */
    static final String INACTIVE_TEACHER_EMAIL = "goncalo.teixeira@studymatch.pt";
    /** Students removed from a unit this year (inactive enrollments); in BD after its groups were formed. */
    static final Map<String, List<Integer>> REMOVED_FROM_UNIT = orderedMap("BD", List.of(5, 26), "PW", List.of(9));

    /** A curricular unit and the group configuration of its "Projeto 1": group size and the role of each member. */
    private record UnitSeed(String code, String name, int ects, List<String> roles) {}

    private record CourseSeed(String code, String name, List<String> unitCodes) {}

    private record TeacherSeed(String name, String email, List<String> unitCodes) {}

    private static final List<UnitSeed> UNITS = List.of(
            new UnitSeed("ES", "Engenharia de Software", 6, List.of("Líder", "Programador", "Programador", "Tester")),
            new UnitSeed("BD", "Bases de Dados", 6, List.of("Líder", "Modelador de Dados", "Programador")),
            new UnitSeed("PW", "Programação Web", 5, List.of("Frontend", "Backend")),
            new UnitSeed("IA", "Inteligência Artificial", 8,
                    List.of("Líder", "Investigador", "Programador", "Analista de Dados")),
            new UnitSeed("MD", "Matemática Discreta", 7, List.of("Líder", "Redator", "Revisor")),
            new UnitSeed("EST", "Estatística", 6, List.of("Analista de Dados", "Redator", "Revisor")),
            new UnitSeed("GP", "Gestão de Projetos", 4, List.of("Gestor", "Analista", "Comunicador")),
            new UnitSeed("LOG", "Logística", 6, List.of("Líder", "Planeador", "Analista", "Redator")),
            new UnitSeed("IO", "Investigação Operacional", 6, List.of("Modelador", "Programador", "Analista")),
            new UnitSeed("ECO", "Economia", 6, List.of("Investigador", "Redator")),
            new UnitSeed("CONT", "Contabilidade", 6, List.of("Contabilista", "Auditor", "Redator")),
            new UnitSeed("MKT", "Marketing", 5, List.of("Estratega", "Designer", "Analista de Mercado", "Comunicador")),
            new UnitSeed("DCOM", "Direito Comercial", 6, List.of("Investigador de Jurisprudência", "Redator", "Orador")),
            new UnitSeed("DC", "Direito Constitucional", 6,
                    List.of("Investigador de Jurisprudência", "Redator", "Orador", "Revisor")),
            new UnitSeed("DCIV", "Direito Civil", 7, List.of("Redator", "Orador")),
            new UnitSeed("DP", "Direito Penal", 6, List.of("Investigador de Jurisprudência", "Orador", "Revisor")));

    private static final List<CourseSeed> COURSES = List.of(
            new CourseSeed("LEI", "Engenharia Informática", List.of("ES", "BD", "PW", "IA", "MD", "EST")),
            new CourseSeed("EGI", "Engenharia e Gestão Industrial", List.of("LOG", "GP", "BD", "IO", "ECO")),
            new CourseSeed("LG", "Gestão", List.of("GP", "ECO", "EST", "CONT", "MKT", "DCOM")),
            new CourseSeed("LD", "Direito", List.of("DC", "DCIV", "DP", "DCOM")));

    private static final List<TeacherSeed> TEACHERS = List.of(
            new TeacherSeed("Ana Ribeiro", "ana.ribeiro@studymatch.pt", List.of("ES", "GP")),
            new TeacherSeed("Bruno Costa", "bruno.costa@studymatch.pt", List.of("BD", "LOG")),
            new TeacherSeed("Carla Mendes", "carla.mendes@studymatch.pt", List.of("PW", "ES")),
            new TeacherSeed("Diogo Faria", "diogo.faria@studymatch.pt", List.of("IA", "MD")),
            new TeacherSeed("Eva Marques", "eva.marques@studymatch.pt", List.of("EST", "IO")),
            new TeacherSeed("Filipe Nogueira", "filipe.nogueira@studymatch.pt", List.of("ECO", "CONT", "MKT")),
            new TeacherSeed("Helena Pinto", "helena.pinto@studymatch.pt", List.of("DC", "DCOM")),
            new TeacherSeed("Isabel Rocha", "isabel.rocha@studymatch.pt", List.of("DCIV", "DP")),
            // Deactivated after being saved: they lose MKT, which Filipe Nogueira still teaches
            new TeacherSeed("Gonçalo Teixeira", INACTIVE_TEACHER_EMAIL, List.of("MKT")));

    private static final List<String> FIRST_NAMES = List.of(
            "Ana", "Bruno", "Carolina", "Diogo", "Eduarda", "Francisco", "Gabriela", "Hugo", "Inês",
            "João", "Lara", "Miguel", "Nuno", "Olívia", "Pedro", "Rita", "Tiago");
    private static final List<String> LAST_NAMES = List.of(
            "Silva", "Santos", "Ferreira", "Pereira", "Oliveira", "Costa", "Rodrigues", "Martins",
            "Sousa", "Fernandes", "Gonçalves", "Gomes", "Lopes");

    /** The repositories the data is saved through. */
    record Repositories(CourseRepository courses, CurricularUnitRepository units, TeacherRepository teachers,
                        StudentRepository students, StudentCurricularUnitRepository grades,
                        UnitEnrollmentRepository unitEnrollments, GroupAssignmentRepository assignments,
                        GroupConfigurationRepository configurations, RolePreferenceRepository preferences,
                        GroupRepository groups, QuizResultRepository quizResults) {}

    /** The services that create what a teacher or the administrator would create in the platform. */
    record Services(GroupConfigurationService configurations, GroupService groups,
                    RoleDistributionService roleDistribution, ColdStartDistributionService coldStartDistribution,
                    EnrollmentService enrollments, StudentService students, TeacherService teachers) {}

    private final Repositories repositories;
    private final Services services;
    private final TransactionTemplate transactionTemplate;
    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    /**
     * Takes the repositories and services the data is saved through, and the transaction manager that keeps the
     * seed all-or-nothing.
     */
    public DataSeeder(CourseRepository courseRepository,
                      CurricularUnitRepository curricularUnitRepository,
                      TeacherRepository teacherRepository,
                      StudentRepository studentRepository,
                      StudentCurricularUnitRepository studentUnitRepository,
                      UnitEnrollmentRepository unitEnrollmentRepository,
                      GroupAssignmentRepository groupAssignmentRepository,
                      GroupConfigurationRepository groupConfigurationRepository,
                      RolePreferenceRepository rolePreferenceRepository,
                      GroupRepository groupRepository,
                      QuizResultRepository quizResultRepository,
                      GroupConfigurationService groupConfigurationService,
                      GroupService groupService,
                      RoleDistributionService roleDistributionService,
                      ColdStartDistributionService coldStartDistributionService,
                      EnrollmentService enrollmentService,
                      StudentService studentService,
                      TeacherService teacherService,
                      PlatformTransactionManager transactionManager) {
        this.repositories = new Repositories(courseRepository, curricularUnitRepository, teacherRepository,
                studentRepository, studentUnitRepository, unitEnrollmentRepository, groupAssignmentRepository,
                groupConfigurationRepository, rolePreferenceRepository, groupRepository, quizResultRepository);
        this.services = new Services(groupConfigurationService, groupService, roleDistributionService,
                coldStartDistributionService, enrollmentService, studentService, teacherService);
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    /**
     * Seeds the database when the application starts. If the seed fails, nothing is inserted and only a
     * warning is logged, so the application still starts; the warning tells a clash with existing data
     * (same codes or e-mails) apart from any other database error.
     */
    @Override
    public void run(ApplicationArguments args) {
        try {
            if (seed()) {
                log.info("Seed de desenvolvimento: foram inseridos os dados de teste ({} estudantes)", STUDENT_COUNT);
            } else {
                log.info("Seed de desenvolvimento: os dados de teste já lá estavam, não foi inserido nada");
            }
        } catch (DataIntegrityViolationException e) {
            log.warn("Seed de desenvolvimento não aplicado: a base de dados já tem dados com os mesmos códigos "
                    + "ou emails. Para o aplicar, apague a base de dados 'studymatch' e reinicie. Causa: {}",
                    e.getMostSpecificCause().getMessage());
        } catch (DataAccessException | TransactionException e) {
            log.warn("Seed de desenvolvimento não aplicado: erro na base de dados. Causa: {}",
                    e.getMostSpecificCause().getMessage());
        } catch (ResponseStatusException e) {
            log.warn("Seed de desenvolvimento não aplicado: {}", e.getReason());
        }
    }

    /**
     * Inserts all the test data in one transaction. Returns false, and changes nothing, if the data
     * is already there.
     */
    public boolean seed() {
        return Boolean.TRUE.equals(transactionTemplate.execute(status -> {
            if (repositories.students().findByNumberStudent(MARKER_STUDENT_NUMBER) != null) {
                return false;
            }
            insertAll();
            return true;
        }));
    }

    private void insertAll() {
        String currentYear = AcademicYears.current();
        String previousYear = AcademicYears.previous(currentYear);
        Map<String, CurricularUnit> units = saveUnits();
        Map<String, Course> courses = saveCourses(units);
        String passwordHash = passwordEncoder.encode(SEED_PASSWORD);
        Map<String, Teacher> teacherOfUnit = saveTeachers(units, passwordHash);

        // Students, with their quiz, grades and enrollments of both years
        Map<String, List<Integer>> thisYear = new LinkedHashMap<>();
        Map<String, List<Integer>> lastYear = new LinkedHashMap<>();
        UNITS.forEach(unit -> {
            thisYear.put(unit.code(), new ArrayList<>());
            lastYear.put(unit.code(), new ArrayList<>());
        });
        Random random = new Random(56); // fixed seed, so every run gives the same grades
        Map<Integer, Student> students = new LinkedHashMap<>();
        for (int index = 1; index <= STUDENT_COUNT; index++) {
            students.put(index, saveStudent(index, courses, units, thisYear, lastYear, random, passwordHash));
        }

        // Previous academic year: archived assignments with their groups
        for (String code : ARCHIVED_UNITS) {
            saveArchivedAssignment(unitSeed(code), units.get(code), teacherOfUnit.get(code), previousYear,
                    lastYear.get(code));
        }

        // Current academic year: "Projeto 1" everywhere, "Projeto 2" and cold start in some units
        for (UnitSeed seed : UNITS) {
            GroupAssignment first = saveRolesAssignment(units.get(seed.code()), teacherOfUnit.get(seed.code()),
                    currentYear, FIRST_ASSIGNMENT, seed.roles(), thisYear.get(seed.code()), seed.code().equals("ES"));
            if (GROUPS_FORMED_UNITS.contains(seed.code())) {
                services.groups().saveGroups(first.getIdAssignment());
            }
        }
        SECOND_ASSIGNMENTS.forEach((code, roles) -> {
            GroupAssignment second = saveRolesAssignment(units.get(code), teacherOfUnit.get(code), currentYear,
                    SECOND_ASSIGNMENT, roles, thisYear.get(code), false);
            if (code.equals(SECOND_FORMED_UNIT)) {
                services.groups().saveGroups(second.getIdAssignment());
            }
        });
        COLD_START_UNITS.forEach((code, size) -> {
            GroupAssignment coldStart = repositories.assignments().save(new GroupAssignment(
                    units.get(code), currentYear, COLD_START_ASSIGNMENT, teacherOfUnit.get(code)));
            services.configurations().createConfiguration(coldStart.getIdAssignment(),
                    new GroupConfigurationRequest(size, null, GroupFormationMode.COLD_START));
            if (code.equals(COLD_START_FORMED_UNIT)) {
                services.groups().saveGroups(coldStart.getIdAssignment());
            }
        });

        // What the administrator did afterwards: students removed from a unit, a student and a teacher deactivated
        REMOVED_FROM_UNIT.forEach((code, indexes) -> indexes.forEach(index ->
                services.enrollments().removeStudent(units.get(code).getIdUnit(), studentNumber(index))));
        services.students().setActive(students.get(INACTIVE_STUDENT).getIdStudent(), false);
        Teacher inactiveTeacher = repositories.teachers().findByEmailTeacher(INACTIVE_TEACHER_EMAIL);
        services.teachers().setActive(inactiveTeacher.getIdTeacher(), false);
    }

    /**
     * Saves an assignment of this year in roles mode, creates its configuration through the service (which
     * notifies the students) and saves the students' role preferences.
     */
    private GroupAssignment saveRolesAssignment(CurricularUnit unit, Teacher teacher, String academicYear, String name,
                                                List<String> roles, List<Integer> studentIndexes, boolean contested) {
        GroupAssignment assignment = repositories.assignments().save(
                new GroupAssignment(unit, academicYear, name, teacher));
        GroupConfiguration configuration = services.configurations().createConfiguration(
                assignment.getIdAssignment(), new GroupConfigurationRequest(roles.size(), roles));
        savePreferences(configuration, roles, studentIndexes, contested);
        return assignment;
    }

    /**
     * An archived "Projeto 1" of the previous academic year, with the students who took the unit then and their
     * groups, formed by the same algorithms the platform uses (role distribution or, in
     * {@link #ARCHIVED_COLD_START_UNIT}, the quiz profiles). The services refuse to change an archived assignment,
     * so the configuration and the groups are saved here directly.
     */
    private void saveArchivedAssignment(UnitSeed seed, CurricularUnit unit, Teacher teacher, String previousYear,
                                        List<Integer> studentIndexes) {
        GroupAssignment assignment = new GroupAssignment(unit, previousYear, FIRST_ASSIGNMENT, teacher);
        assignment.setStatus(AssignmentStatus.ARCHIVED);
        repositories.assignments().save(assignment);

        List<GroupSummary> formed;
        if (seed.code().equals(ARCHIVED_COLD_START_UNIT)) {
            repositories.configurations().save(GroupConfiguration.coldStart(assignment, seed.roles().size()));
            formed = services.coldStartDistribution().getDistribution(assignment.getIdAssignment()).groups();
        } else {
            GroupConfiguration configuration = repositories.configurations().save(
                    new GroupConfiguration(assignment, seed.roles().size(), seed.roles()));
            savePreferences(configuration, seed.roles(), studentIndexes, false);
            formed = services.roleDistribution().getDistribution(assignment.getIdAssignment()).groups();
        }
        for (GroupSummary summary : formed) {
            Group group = new Group(assignment, summary.groupNumber(), summary.gradeAverage());
            for (Member member : summary.members()) {
                group.addMember(member.studentNumber(), member.gradeAverage(), member.role(), member.preferenceRank());
            }
            repositories.groups().save(group);
        }
    }

    private Map<String, CurricularUnit> saveUnits() {
        Map<String, CurricularUnit> units = new LinkedHashMap<>();
        for (UnitSeed seed : UNITS) {
            CurricularUnit unit = new CurricularUnit(null, seed.code(), seed.name());
            unit.setEcts(seed.ects());
            units.put(seed.code(), repositories.units().save(unit));
        }
        return units;
    }

    private Map<String, Course> saveCourses(Map<String, CurricularUnit> units) {
        Map<String, Course> courses = new LinkedHashMap<>();
        for (CourseSeed seed : COURSES) {
            Course course = new Course(null, seed.code(), seed.name());
            seed.unitCodes().forEach(code -> course.addCurricularUnit(units.get(code)));
            courses.put(seed.code(), repositories.courses().save(course));
        }
        return courses;
    }

    /**
     * Saves the teachers with their units and returns, for each unit, the first teacher who teaches it (the one
     * who creates its assignments).
     */
    private Map<String, Teacher> saveTeachers(Map<String, CurricularUnit> units, String passwordHash) {
        Map<String, Teacher> teacherOfUnit = new LinkedHashMap<>();
        for (TeacherSeed seed : TEACHERS) {
            Teacher teacher = new Teacher(null, seed.name(), seed.email());
            teacher.setPasswordTeacher(passwordHash);
            seed.unitCodes().forEach(code -> teacher.getCurricularUnits().add(units.get(code)));
            repositories.teachers().save(teacher);
            seed.unitCodes().forEach(code -> teacherOfUnit.putIfAbsent(code, teacher));
        }
        return teacherOfUnit;
    }

    /**
     * Saves one student with their quiz answers, enrolls them in their units in both enrollment tables (this year,
     * and last year in the archived units they took then), gives them their grades and stores the average.
     */
    private Student saveStudent(int index, Map<String, Course> courses, Map<String, CurricularUnit> units,
                                Map<String, List<Integer>> thisYear, Map<String, List<Integer>> lastYear,
                                Random random, String passwordHash) {
        String currentYear = AcademicYears.current();
        String previousYear = AcademicYears.previous(currentYear);
        String number = studentNumber(index);
        Student student = new Student(null, number, studentName(index),
                "a" + number + "@alunos.studymatch.pt", 2023 + index % 3);
        student.setPasswordStudent(passwordHash);
        student.setBirthday(LocalDate.of(2002 + index % 4, 1 + index % 12, 1 + index % 28));
        student.setCourse(courses.get(courseCodeOf(index)));
        repositories.students().save(student);
        if (index % NO_QUIZ_EVERY != 0) {
            repositories.quizResults().save(new QuizResult(student, quizAnswers(index)));
        }

        List<String> unitCodes = unitCodesOf(index);
        List<StudentCurricularUnit> grades = new ArrayList<>();
        for (int position = 0; position < unitCodes.size(); position++) {
            String code = unitCodes.get(position);
            CurricularUnit unit = units.get(code);
            History history = historyOf(index, code);
            if (history != History.NONE) {
                grades.add(saveGrade(student, unit, previousYear, history.lastYearGrade(index)));
                repositories.unitEnrollments().save(new UnitEnrollment(unit, number, previousYear));
                lastYear.get(code).add(index);
            }
            if (history == History.PASSED) {
                continue; // done last year: not enrolled this year
            }
            Double grade = history == History.NONE ? gradeOf(index, position, random) : history.thisYearGrade(index);
            grades.add(saveGrade(student, unit, currentYear, grade));
            repositories.unitEnrollments().save(new UnitEnrollment(unit, number, currentYear));
            thisYear.get(code).add(index);
        }
        student.setGradeAverage(GradeAverageService.weightedAverage(grades));
        return student;
    }

    private StudentCurricularUnit saveGrade(Student student, CurricularUnit unit, String academicYear, Double grade) {
        StudentCurricularUnit enrollment = new StudentCurricularUnit(student, unit, academicYear);
        enrollment.setCuGrade(grade);
        return repositories.grades().save(enrollment);
    }

    /** What a student did in a unit in the previous academic year. */
    enum History {
        /** First time this year. */
        NONE,
        /** Passed last year, so not enrolled this year. */
        PASSED,
        /** Failed last year with {@link #FAILED_GRADE} and takes it again, with a better grade this year. */
        IMPROVED,
        /** Passed last year with 12 and takes it again to improve, but gets 10 ({@link #WORSE_STUDENT}). */
        WORSE,
        /** Failed last year with 8 and takes it again, still without a grade ({@link #PENDING_STUDENT}). */
        PENDING;

        Double lastYearGrade(int index) {
            return switch (this) {
                case PASSED -> extremeGrade(index, 10.0 + index % 9);
                case IMPROVED -> FAILED_GRADE;
                case WORSE -> 12.0;
                case PENDING -> 8.0;
                case NONE -> null;
            };
        }

        Double thisYearGrade(int index) {
            return switch (this) {
                case IMPROVED -> 12.0 + index % 6;
                case WORSE -> 10.0;
                default -> null;
            };
        }
    }

    /** The history of the student in a unit; only {@link #ARCHIVED_UNITS} have one. */
    static History historyOf(int index, String unitCode) {
        if (!ARCHIVED_UNITS.contains(unitCode) || COLD_START_STUDENTS.contains(index)) {
            return History.NONE;
        }
        if (index == WORSE_STUDENT && unitCode.equals("CONT")) {
            return History.WORSE;
        }
        if (index == PENDING_STUDENT && unitCode.equals("DC")) {
            return History.PENDING;
        }
        if (index % 10 == 7) {
            return History.IMPROVED;
        }
        return index % 4 == 1 ? History.PASSED : History.NONE;
    }

    /**
     * Saves how each student ranks the roles of a configuration, skipping every {@link #NO_PREFERENCE_EVERY}th
     * student. With {@code contested}, three out of four students put {@link #CONTESTED_ROLE} first.
     */
    private void savePreferences(GroupConfiguration configuration, List<String> configurationRoles,
                                 List<Integer> studentIndexes, boolean contested) {
        List<String> roles = configurationRoles.stream().distinct().toList();
        for (int index : studentIndexes) {
            if (index % NO_PREFERENCE_EVERY == 0) {
                continue;
            }
            List<String> ranking = rotate(roles, index);
            if (contested && index % 4 != 0) {
                ranking.remove(CONTESTED_ROLE);
                ranking.add(0, CONTESTED_ROLE);
            }
            repositories.preferences().save(new RolePreference(configuration, studentNumber(index), ranking));
        }
    }

    /**
     * The 18 quiz answers of a student. The dominant profile rotates with the index; most students have it 7 times
     * (and 3, 3, 3 and 2 times the others), and every {@link #TIED_QUIZ_EVERY}th student ties two profiles 6 to 6.
     */
    static List<QuizRole> quizAnswers(int index) {
        QuizRole[] roles = QuizRole.values();
        int[] counts = index % TIED_QUIZ_EVERY == 0 ? new int[] {6, 6, 2, 2, 2} : new int[] {7, 3, 3, 3, 2};
        List<QuizRole> answers = new ArrayList<>();
        for (int i = 0; i < roles.length; i++) {
            answers.addAll(Collections.nCopies(counts[i], roles[(index + i) % roles.length]));
        }
        Collections.rotate(answers, index);
        return answers;
    }

    static String studentNumber(int index) {
        return String.format("2026%03d", index);
    }

    private static String studentName(int index) {
        return FIRST_NAMES.get((index - 1) % FIRST_NAMES.size()) + " " + LAST_NAMES.get((index - 1) % LAST_NAMES.size());
    }

    /** LEI: 1 to 24 and 95 to 102; EGI: 25 to 34 and 103 to 120; Gestão: 35 to 64; Direito: 65 to 94. */
    static String courseCodeOf(int index) {
        if (index <= 24 || (index >= 95 && index <= 102)) {
            return "LEI";
        }
        if (index <= 34 || index >= 103) {
            return "EGI";
        }
        return index <= 64 ? "LG" : "LD";
    }

    /**
     * The units of the student's course, plus a unit of another course for EGI students 25 to 31 (ES, of LEI)
     * and Direito students 65 to 70 (ECO, of Gestão).
     */
    static List<String> unitCodesOf(int index) {
        List<String> codes = new ArrayList<>(COURSES.stream()
                .filter(course -> course.code().equals(courseCodeOf(index)))
                .findFirst().orElseThrow().unitCodes());
        if (index >= 25 && index <= 31) {
            codes.add(0, "ES");
        }
        if (index >= 65 && index <= 70) {
            codes.add("ECO");
        }
        return codes;
    }

    /**
     * The student's grade in their n-th unit this year: none for the cold-start students, 20, 0 or alternating for
     * the three extreme students, and anything from 6 to 19 for everyone else, with roughly one unit in ten still
     * ungraded.
     */
    private static Double gradeOf(int index, int position, Random random) {
        if (COLD_START_STUDENTS.contains(index)) {
            return null;
        }
        if (index <= 3) {
            return extremeGrade(index, position % 2 == 0 ? 0.0 : 20.0);
        }
        if (random.nextInt(10) == 0) {
            return null;
        }
        return (double) (6 + random.nextInt(14));
    }

    /** Student 1 only has 20s and student 2 only 0s; anyone else gets {@code otherwise}. */
    private static Double extremeGrade(int index, Double otherwise) {
        return switch (index) {
            case 1 -> 20.0;
            case 2 -> 0.0;
            default -> otherwise;
        };
    }

    private static UnitSeed unitSeed(String code) {
        return UNITS.stream().filter(seed -> seed.code().equals(code)).findFirst().orElseThrow();
    }

    private static List<String> rotate(List<String> roles, int steps) {
        List<String> rotated = new ArrayList<>();
        for (int i = 0; i < roles.size(); i++) {
            rotated.add(roles.get((i + steps) % roles.size()));
        }
        return rotated;
    }

    /** A map that keeps the order its entries are given in. */
    @SuppressWarnings("unchecked")
    private static <V> Map<String, V> orderedMap(Object... keysAndValues) {
        Map<String, V> map = new LinkedHashMap<>();
        for (int i = 0; i < keysAndValues.length; i += 2) {
            map.put((String) keysAndValues[i], (V) keysAndValues[i + 1]);
        }
        return Collections.unmodifiableMap(map);
    }
}
