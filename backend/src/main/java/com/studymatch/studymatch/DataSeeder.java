package com.studymatch.studymatch;

import com.studymatch.studymatch.model.AssignmentStatus;
import com.studymatch.studymatch.model.Course;
import com.studymatch.studymatch.model.CurricularUnit;
import com.studymatch.studymatch.model.Group;
import com.studymatch.studymatch.model.GroupAssignment;
import com.studymatch.studymatch.model.GroupConfiguration;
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
import com.studymatch.studymatch.repository.RolePreferenceRepository;
import com.studymatch.studymatch.repository.StudentCurricularUnitRepository;
import com.studymatch.studymatch.repository.StudentRepository;
import com.studymatch.studymatch.repository.TeacherRepository;
import com.studymatch.studymatch.repository.UnitEnrollmentRepository;
import com.studymatch.studymatch.service.AcademicYears;
import com.studymatch.studymatch.service.GradeAverageService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * Fills an empty development database with test data: two courses, their curricular units, teachers,
 * 34 students with grades, a group assignment "Projeto 1" for each unit in the current academic year, with its
 * group configuration and the students' role preferences, and an archived assignment of ES in the previous academic
 * year with its groups already formed (issue #115).
 *
 * The bean only exists with the Spring profile {@code dev}, so it never runs in the tests or in production.
 * Everything goes in one transaction, and only if the first seeded student is not there yet, so restarting
 * the application does not duplicate anything.
 *
 * The data deliberately includes the awkward cases worth trying by hand on the profile and the group formation:
 * <ul>
 *     <li>students with no grades yet (cold start): {@link #COLD_START_STUDENTS};</li>
 *     <li>extreme grades: student 1 has only 20s, student 2 only 0s and student 3 alternates between the two;</li>
 *     <li>students who never answered the quiz: every {@link #NO_PREFERENCE_EVERY}th student;</li>
 *     <li>a role far more students want than there are places for: {@link #CONTESTED_ROLE} in ES;</li>
 *     <li>units whose number of students does not divide evenly by the group size: ES, BD, GP and LOG;</li>
 *     <li>students taking a unit from another course: EGI students 25 to 31 also take ES, which belongs
 *     to LEI (a student's units do not have to be those of their course).</li>
 * </ul>
 */
@Component
@Profile("dev")
public class DataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);

    /** How many students are seeded; their numbers run from 2026001 to 2026034. */
    static final int STUDENT_COUNT = 34;
    /** Number of the first seeded student: if it is already in the database, the seed has run before. */
    static final String MARKER_STUDENT_NUMBER = studentNumber(1);
    /** Students enrolled in their units but with no grade at all (cold start). */
    static final Set<Integer> COLD_START_STUDENTS = Set.of(22, 23, 34);
    /** Students whose index is a multiple of this one never answered the quiz, so they have no preferences. */
    static final int NO_PREFERENCE_EVERY = 5;

    /**
     * Students 7, 17, 27, 37… (index % RETAKE_EVERY == RETAKE_REMAINDER) failed their first unit last academic year with
     * {@link #FAILED_GRADE} and take it again this year, so the best grade is the one that counts (cold start
     * students excluded: they have no grades).
     */
    static final int RETAKE_EVERY = 10;
    static final int RETAKE_REMAINDER = 7;
    static final double FAILED_GRADE = 7.0;
    /** The role most ES students put first, far more than the groups have room for. */
    static final String CONTESTED_ROLE = "Líder";
    static final String SEED_PASSWORD = "Passwordteste123";
    /** Name of the assignment every unit gets in the current academic year. */
    static final String ASSIGNMENT_NAME = "Projeto 1";
    /** Unit with an archived assignment in the previous academic year. */
    static final String ARCHIVED_UNIT = "ES";
    /** How many students of {@link #ARCHIVED_UNIT} were in the archived assignment's groups. */
    static final int ARCHIVED_STUDENTS = 16;

    /** A curricular unit and its group configuration: how big each group is and the role of each member. */
    private record UnitSeed(String code, String name, int ects, int groupSize, List<String> roles) {}

    private record CourseSeed(String code, String name, List<String> unitCodes) {}

    private record TeacherSeed(String name, String email, List<String> unitCodes) {}

    private static final List<UnitSeed> UNITS = List.of(
            new UnitSeed("ES", "Engenharia de Software", 6, 4, List.of("Líder", "Programador", "Programador", "Tester")),
            new UnitSeed("BD", "Bases de Dados", 6, 3, List.of("Líder", "Modelador de Dados", "Programador")),
            new UnitSeed("PW", "Programação Web", 5, 2, List.of("Frontend", "Backend")),
            new UnitSeed("IA", "Inteligência Artificial", 8, 4,
                    List.of("Líder", "Investigador", "Programador", "Analista de Dados")),
            new UnitSeed("MD", "Matemática Discreta", 7, 3, List.of("Líder", "Redator", "Revisor")),
            new UnitSeed("GP", "Gestão de Projetos", 4, 3, List.of("Gestor", "Analista", "Comunicador")),
            new UnitSeed("LOG", "Logística", 6, 4, List.of("Líder", "Planeador", "Analista", "Redator")));

    private static final List<CourseSeed> COURSES = List.of(
            new CourseSeed("LEI", "Engenharia Informática", List.of("ES", "BD", "PW", "IA", "MD")),
            new CourseSeed("EGI", "Engenharia e Gestão Industrial", List.of("LOG", "GP", "BD")));

    private static final List<TeacherSeed> TEACHERS = List.of(
            new TeacherSeed("Ana Ribeiro", "ana.ribeiro@studymatch.pt", List.of("ES", "GP")),
            new TeacherSeed("Bruno Costa", "bruno.costa@studymatch.pt", List.of("BD", "LOG")),
            new TeacherSeed("Carla Mendes", "carla.mendes@studymatch.pt", List.of("PW", "ES")),
            new TeacherSeed("Diogo Faria", "diogo.faria@studymatch.pt", List.of("IA", "MD")));

    private static final List<String> FIRST_NAMES = List.of(
            "Ana", "Bruno", "Carolina", "Diogo", "Eduarda", "Francisco", "Gabriela", "Hugo", "Inês",
            "João", "Lara", "Miguel", "Nuno", "Olívia", "Pedro", "Rita", "Tiago");
    private static final List<String> LAST_NAMES = List.of(
            "Silva", "Santos", "Ferreira", "Pereira", "Oliveira", "Costa", "Rodrigues", "Martins",
            "Sousa", "Fernandes", "Gonçalves", "Gomes", "Lopes");

    private final CourseRepository courseRepository;
    private final CurricularUnitRepository curricularUnitRepository;
    private final TeacherRepository teacherRepository;
    private final StudentRepository studentRepository;
    private final StudentCurricularUnitRepository studentUnitRepository;
    private final UnitEnrollmentRepository unitEnrollmentRepository;
    private final GroupAssignmentRepository groupAssignmentRepository;
    private final GroupConfigurationRepository groupConfigurationRepository;
    private final RolePreferenceRepository rolePreferenceRepository;
    private final GroupRepository groupRepository;
    private final TransactionTemplate transactionTemplate;
    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    /**
     * Takes the repositories the data is saved through and the transaction manager that keeps the seed all-or-nothing.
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
                      PlatformTransactionManager transactionManager) {
        this.courseRepository = courseRepository;
        this.curricularUnitRepository = curricularUnitRepository;
        this.teacherRepository = teacherRepository;
        this.studentRepository = studentRepository;
        this.studentUnitRepository = studentUnitRepository;
        this.unitEnrollmentRepository = unitEnrollmentRepository;
        this.groupAssignmentRepository = groupAssignmentRepository;
        this.groupConfigurationRepository = groupConfigurationRepository;
        this.rolePreferenceRepository = rolePreferenceRepository;
        this.groupRepository = groupRepository;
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
        }
    }

    /**
     * Inserts all the test data in one transaction. Returns false, and changes nothing, if the data
     * is already there.
     */
    public boolean seed() {
        return Boolean.TRUE.equals(transactionTemplate.execute(status -> {
            if (studentRepository.findByNumberStudent(MARKER_STUDENT_NUMBER) != null) {
                return false;
            }
            insertAll();
            return true;
        }));
    }

    private void insertAll() {
        Map<String, CurricularUnit> units = saveUnits();
        Map<String, Course> courses = saveCourses(units);
        String passwordHash = passwordEncoder.encode(SEED_PASSWORD);
        Map<String, Teacher> teacherOfUnit = saveTeachers(units, passwordHash);
        Map<String, List<Integer>> studentsByUnit = new LinkedHashMap<>();
        UNITS.forEach(unit -> studentsByUnit.put(unit.code(), new ArrayList<>()));
        Random random = new Random(56); // fixed seed, so every run gives the same grades
        for (int index = 1; index <= STUDENT_COUNT; index++) {
            saveStudent(index, courses, units, studentsByUnit, random, passwordHash);
        }

        String academicYear = AcademicYears.current();
        for (UnitSeed unitSeed : UNITS) {
            GroupAssignment assignment = groupAssignmentRepository.save(new GroupAssignment(
                    units.get(unitSeed.code()), academicYear, ASSIGNMENT_NAME, teacherOfUnit.get(unitSeed.code())));
            GroupConfiguration configuration = groupConfigurationRepository.save(new GroupConfiguration(
                    assignment, unitSeed.groupSize(), unitSeed.roles()));
            savePreferences(unitSeed, configuration, studentsByUnit.get(unitSeed.code()));
        }
        saveArchivedAssignment(units.get(ARCHIVED_UNIT), teacherOfUnit.get(ARCHIVED_UNIT),
                studentsByUnit.get(ARCHIVED_UNIT));
    }

    /**
     * The previous academic year of {@link #ARCHIVED_UNIT}: the first {@link #ARCHIVED_STUDENTS} students of the
     * unit were enrolled then too, and the assignment "Projeto 1" of that year is archived with its groups formed
     * (each member with the role of their place in the group).
     */
    private void saveArchivedAssignment(CurricularUnit unit, Teacher teacher, List<Integer> studentIndexes) {
        UnitSeed unitSeed = UNITS.stream().filter(seed -> seed.code().equals(unit.getCodeUnit())).findFirst().orElseThrow();
        String previousYear = AcademicYears.previous(AcademicYears.current());
        GroupAssignment assignment = new GroupAssignment(unit, previousYear, ASSIGNMENT_NAME, teacher);
        assignment.setStatus(AssignmentStatus.ARCHIVED);
        groupAssignmentRepository.save(assignment);
        groupConfigurationRepository.save(new GroupConfiguration(assignment, unitSeed.groupSize(), unitSeed.roles()));

        List<Integer> students = studentIndexes.subList(0, ARCHIVED_STUDENTS);
        for (int start = 0; start < students.size(); start += unitSeed.groupSize()) {
            Group group = new Group(assignment, start / unitSeed.groupSize() + 1, null);
            for (int position = 0; position < unitSeed.groupSize(); position++) {
                String number = studentNumber(students.get(start + position));
                unitEnrollmentRepository.save(new UnitEnrollment(unit, number, previousYear));
                group.addMember(number, null, unitSeed.roles().get(position), null);
            }
            groupRepository.save(group);
        }
    }

    private Map<String, CurricularUnit> saveUnits() {
        Map<String, CurricularUnit> units = new LinkedHashMap<>();
        for (UnitSeed seed : UNITS) {
            CurricularUnit unit = new CurricularUnit(null, seed.code(), seed.name());
            unit.setEcts(seed.ects());
            units.put(seed.code(), curricularUnitRepository.save(unit));
        }
        return units;
    }

    private Map<String, Course> saveCourses(Map<String, CurricularUnit> units) {
        Map<String, Course> courses = new LinkedHashMap<>();
        for (CourseSeed seed : COURSES) {
            Course course = new Course(null, seed.code(), seed.name());
            seed.unitCodes().forEach(code -> course.addCurricularUnit(units.get(code)));
            courses.put(seed.code(), courseRepository.save(course));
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
            teacherRepository.save(teacher);
            seed.unitCodes().forEach(code -> teacherOfUnit.putIfAbsent(code, teacher));
        }
        return teacherOfUnit;
    }

    /**
     * Saves one student, enrolls them in their units (in both enrollment tables), gives them their grades
     * and stores the average worked out from those grades.
     */
    private void saveStudent(int index, Map<String, Course> courses, Map<String, CurricularUnit> units,
                             Map<String, List<Integer>> studentsByUnit, Random random, String passwordHash) {
        String number = studentNumber(index);
        Student student = new Student(null, number, studentName(index),
                "a" + number + "@alunos.studymatch.pt", 2023 + index % 3);
        student.setPasswordStudent(passwordHash);
        student.setBirthday(LocalDate.of(2002 + index % 4, 1 + index % 12, 1 + index % 28));
        student.setCourse(courses.get(courseCodeOf(index)));
        studentRepository.save(student);

        List<String> unitCodes = unitCodesOf(index);
        List<StudentCurricularUnit> enrollments = new ArrayList<>();
        for (int position = 0; position < unitCodes.size(); position++) {
            String code = unitCodes.get(position);
            StudentCurricularUnit enrollment = new StudentCurricularUnit(student, units.get(code));
            enrollment.setCuGrade(gradeOf(index, position, random));
            enrollments.add(studentUnitRepository.save(enrollment));
            if (position == 0 && index % RETAKE_EVERY == RETAKE_REMAINDER && !COLD_START_STUDENTS.contains(index)) {
                StudentCurricularUnit failed = new StudentCurricularUnit(student, units.get(code),
                        AcademicYears.previous(AcademicYears.current()));
                failed.setCuGrade(FAILED_GRADE);
                enrollments.add(studentUnitRepository.save(failed));
            }
            unitEnrollmentRepository.save(new UnitEnrollment(units.get(code), number, AcademicYears.current()));
            studentsByUnit.get(code).add(index);
        }
        student.setGradeAverage(GradeAverageService.weightedAverage(enrollments));
    }

    /**
     * Saves how each student of the unit ranks its roles, skipping every {@link #NO_PREFERENCE_EVERY}th student.
     * In ES, three out of four students put {@link #CONTESTED_ROLE} first.
     */
    private void savePreferences(UnitSeed unitSeed, GroupConfiguration configuration, List<Integer> studentIndexes) {
        List<String> roles = unitSeed.roles().stream().distinct().toList();
        for (int index : studentIndexes) {
            if (index % NO_PREFERENCE_EVERY == 0) {
                continue;
            }
            List<String> ranking = rotate(roles, index);
            if (unitSeed.code().equals("ES") && index % 4 != 0) {
                ranking.remove(CONTESTED_ROLE);
                ranking.add(0, CONTESTED_ROLE);
            }
            rolePreferenceRepository.save(new RolePreference(configuration, studentNumber(index), ranking));
        }
    }

    static String studentNumber(int index) {
        return String.format("2026%03d", index);
    }

    private static String studentName(int index) {
        return FIRST_NAMES.get((index - 1) % FIRST_NAMES.size()) + " " + LAST_NAMES.get((index - 1) % LAST_NAMES.size());
    }

    /** Students 1 to 24 are in LEI and students 25 to 34 in EGI. */
    private static String courseCodeOf(int index) {
        return index <= 24 ? "LEI" : "EGI";
    }

    /**
     * The units of the student's course. EGI students 25 to 31 also take ES, a LEI unit, which leaves ES
     * with 31 students.
     */
    private static List<String> unitCodesOf(int index) {
        List<String> codes = new ArrayList<>(COURSES.stream()
                .filter(course -> course.code().equals(courseCodeOf(index)))
                .findFirst().orElseThrow().unitCodes());
        if (index >= 25 && index <= 31) {
            codes.add(0, "ES");
        }
        return codes;
    }

    /**
     * The student's grade in their n-th unit: none for the cold-start students, 20, 0 or alternating for the
     * three extreme students, and anything from 6 to 19 for everyone else, with roughly one unit in ten still
     * ungraded.
     */
    private static Double gradeOf(int index, int position, Random random) {
        if (COLD_START_STUDENTS.contains(index)) {
            return null;
        }
        switch (index) {
            case 1: return 20.0;
            case 2: return 0.0;
            case 3: return position % 2 == 0 ? 0.0 : 20.0;
            default:
                if (random.nextInt(10) == 0) {
                    return null;
                }
                return (double) (6 + random.nextInt(14));
        }
    }

    private static List<String> rotate(List<String> roles, int steps) {
        List<String> rotated = new ArrayList<>();
        for (int i = 0; i < roles.size(); i++) {
            rotated.add(roles.get((i + steps) % roles.size()));
        }
        return rotated;
    }
}
