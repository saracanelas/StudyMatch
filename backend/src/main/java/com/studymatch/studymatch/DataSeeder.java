package com.studymatch.studymatch;

import com.studymatch.studymatch.model.Course;
import com.studymatch.studymatch.model.CurricularUnit;
import com.studymatch.studymatch.model.GroupConfiguration;
import com.studymatch.studymatch.model.RolePreference;
import com.studymatch.studymatch.model.Student;
import com.studymatch.studymatch.model.StudentCurricularUnit;
import com.studymatch.studymatch.model.Teacher;
import com.studymatch.studymatch.model.UnitEnrollment;
import com.studymatch.studymatch.repository.CourseRepository;
import com.studymatch.studymatch.repository.CurricularUnitRepository;
import com.studymatch.studymatch.repository.GroupConfigurationRepository;
import com.studymatch.studymatch.repository.RolePreferenceRepository;
import com.studymatch.studymatch.repository.StudentCurricularUnitRepository;
import com.studymatch.studymatch.repository.StudentRepository;
import com.studymatch.studymatch.repository.TeacherRepository;
import com.studymatch.studymatch.repository.UnitEnrollmentRepository;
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

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * Fills an empty development database with test data: courses, curricular units, teachers,
 * 34 students with grades, a group configuration (quiz) per unit and the students' role preferences.
 *
 * It only exists with the Spring profile {@code dev}, so it never runs in the tests or in production.
 * Everything is inserted in one transaction, and only when the marker student does not exist yet,
 * so restarting the application does not duplicate the data.
 *
 * Edge cases included on purpose, to test the profile and the group formation by hand:
 * <ul>
 *     <li>students without grades (cold start): {@link #COLD_START_STUDENTS};</li>
 *     <li>extreme grades: student 1 has only 20, student 2 only 0 and student 3 alternates 0 and 20;</li>
 *     <li>students without role preferences: every student whose index is a multiple of 5;</li>
 *     <li>a role wanted by far more students than there are places: "Líder" in ES;</li>
 *     <li>units whose number of students is not divisible by the group size: ES, BD, GP and LOG.</li>
 * </ul>
 */
@Component
@Profile("dev")
public class DataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);

    /** Number of seeded students; their numbers go from 2026001 to 2026034. */
    static final int STUDENT_COUNT = 34;
    /** Number of the first seeded student: if it exists, the seed already ran and nothing is inserted again. */
    static final String MARKER_STUDENT_NUMBER = studentNumber(1);
    /** Students enrolled in their units without any grade (cold start). */
    static final Set<Integer> COLD_START_STUDENTS = Set.of(22, 23, 34);
    /** Every student whose index is a multiple of this has no role preferences. */
    static final int NO_PREFERENCE_EVERY = 5;
    /** Role that most ES students rank first, far more than the groups can take. */
    static final String CONTESTED_ROLE = "Líder";

    /** A curricular unit with its group configuration: size of each group and the role of each member. */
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
    private final GroupConfigurationRepository groupConfigurationRepository;
    private final RolePreferenceRepository rolePreferenceRepository;
    private final TransactionTemplate transactionTemplate;

    /**
     * Receives the repositories the data is saved with and the transaction manager that keeps the seed atomic.
     */
    public DataSeeder(CourseRepository courseRepository,
                      CurricularUnitRepository curricularUnitRepository,
                      TeacherRepository teacherRepository,
                      StudentRepository studentRepository,
                      StudentCurricularUnitRepository studentUnitRepository,
                      UnitEnrollmentRepository unitEnrollmentRepository,
                      GroupConfigurationRepository groupConfigurationRepository,
                      RolePreferenceRepository rolePreferenceRepository,
                      PlatformTransactionManager transactionManager) {
        this.courseRepository = courseRepository;
        this.curricularUnitRepository = curricularUnitRepository;
        this.teacherRepository = teacherRepository;
        this.studentRepository = studentRepository;
        this.studentUnitRepository = studentUnitRepository;
        this.unitEnrollmentRepository = unitEnrollmentRepository;
        this.groupConfigurationRepository = groupConfigurationRepository;
        this.rolePreferenceRepository = rolePreferenceRepository;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    /**
     * Runs the seed when the application starts. If the database already has data with the same codes
     * or e-mails, nothing is inserted and a warning is logged, so the application still starts.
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
     * Inserts all the test data in one transaction. Returns false, without changing anything,
     * when the data was already seeded.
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
        saveTeachers(units);

        Map<String, List<Integer>> studentsByUnit = new LinkedHashMap<>();
        UNITS.forEach(unit -> studentsByUnit.put(unit.code(), new ArrayList<>()));
        Random random = new Random(56); // fixed seed: the same grades every time
        for (int index = 1; index <= STUDENT_COUNT; index++) {
            saveStudent(index, courses, units, studentsByUnit, random);
        }

        for (UnitSeed unitSeed : UNITS) {
            GroupConfiguration configuration = groupConfigurationRepository.save(new GroupConfiguration(
                    units.get(unitSeed.code()), unitSeed.groupSize(), unitSeed.roles()));
            savePreferences(unitSeed, configuration, studentsByUnit.get(unitSeed.code()));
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

    private void saveTeachers(Map<String, CurricularUnit> units) {
        for (TeacherSeed seed : TEACHERS) {
            Teacher teacher = new Teacher(null, seed.name(), seed.email());
            seed.unitCodes().forEach(code -> teacher.getCurricularUnits().add(units.get(code)));
            teacherRepository.save(teacher);
        }
    }

    /**
     * Saves one student, enrolls them in the units of their course (in both enrollment tables),
     * gives them grades and stores the grade average calculated from those grades.
     */
    private void saveStudent(int index, Map<String, Course> courses, Map<String, CurricularUnit> units,
                             Map<String, List<Integer>> studentsByUnit, Random random) {
        String number = studentNumber(index);
        Student student = new Student(null, number, studentName(index),
                "a" + number + "@alunos.studymatch.pt", 2023 + index % 3);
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
            unitEnrollmentRepository.save(new UnitEnrollment(units.get(code), number));
            studentsByUnit.get(code).add(index);
        }
        student.setGradeAverage(GradeAverageService.weightedAverage(enrollments));
    }

    /**
     * Saves the role ranking of the students of a unit, leaving out every {@link #NO_PREFERENCE_EVERY}th student.
     * In ES, three in four students put {@link #CONTESTED_ROLE} first.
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

    /** Students 1-24 attend LEI, students 25-34 attend EGI. */
    private static String courseCodeOf(int index) {
        return index <= 24 ? "LEI" : "EGI";
    }

    /** The units of the student's course; EGI students 25-31 also take ES, so ES has 31 students. */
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
     * Grade of the student in their n-th unit: null for cold-start students, 20 / 0 / alternating for the
     * extreme students, and otherwise a grade from 6 to 19, with about one in ten units still without a grade.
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
