package com.studymatch.studymatch.service;

import com.studymatch.studymatch.dto.ColdStartDistributionResponse;
import com.studymatch.studymatch.dto.RoleDistributionResponse.Member;
import com.studymatch.studymatch.model.CurricularUnit;
import com.studymatch.studymatch.model.GroupConfiguration;
import com.studymatch.studymatch.model.QuizResult;
import com.studymatch.studymatch.model.QuizRole;
import com.studymatch.studymatch.model.Student;
import com.studymatch.studymatch.repository.QuizResultRepository;
import com.studymatch.studymatch.repository.StudentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;

import static com.studymatch.studymatch.model.QuizRole.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Unit tests of {@link ColdStartDistributionService}, with the services and repositories mocked.
 * The algorithm itself is not mocked (it is tested in {@link ColdStartAlgorithmTest}).
 */
class ColdStartDistributionServiceTest {

    private GroupConfigurationService configurationService;
    private EnrollmentService enrollmentService;
    private QuizResultRepository quizResultRepository;
    private StudentRepository studentRepository;
    private ColdStartDistributionService service;

    private final CurricularUnit unit = new CurricularUnit(1L, "SQ", "Software Quality");

    @BeforeEach
    void setUp() {
        configurationService = Mockito.mock(GroupConfigurationService.class);
        enrollmentService = Mockito.mock(EnrollmentService.class);
        quizResultRepository = Mockito.mock(QuizResultRepository.class);
        studentRepository = Mockito.mock(StudentRepository.class);
        service = new ColdStartDistributionService(configurationService, enrollmentService,
                quizResultRepository, studentRepository);
        when(configurationService.getConfiguration(1L)).thenReturn(GroupConfiguration.coldStart(unit, 2));
    }

    private static Student student(String number, String name) {
        return new Student(null, number, name, number + "@x.pt", 2024);
    }

    /** A quiz result with all 18 answers on the given profile. */
    private static QuizResult quiz(Student student, QuizRole profile) {
        return new QuizResult(student, Collections.nCopies(QuizService.QUESTION_COUNT, profile));
    }

    @Test
    @DisplayName("getDistribution forms the groups with the quiz profiles and lists who did not answer")
    void distribution() {
        Student ana = student("1", "Ana");
        Student bruno = student("2", "Bruno");
        Student carla = student("3", "Carla");
        Student duarte = student("4", "Duarte");
        when(enrollmentService.getStudents(1L)).thenReturn(List.of("1", "2", "3", "4"));
        when(studentRepository.findByNumberStudentIn(any())).thenReturn(List.of(ana, bruno, carla, duarte));
        // Ana and Bruno are both leaders, Carla is creative, Duarte did not answer
        when(quizResultRepository.findByStudent_NumberStudentIn(any())).thenReturn(List.of(
                quiz(ana, LEADER), quiz(bruno, LEADER), quiz(carla, CREATIVE)));

        ColdStartDistributionResponse response = service.getDistribution(1L);

        assertEquals(4, response.numberOfStudents());
        assertEquals(2, response.groupSize());
        assertEquals(2, response.numberOfGroups());
        assertEquals(List.of("4"), response.studentsWithoutQuiz());
        // The two leaders are split; Carla joins group 1, Duarte fills the last place
        assertEquals(List.of(new Member("1", "Ana", null, "LEADER", null), new Member("3", "Carla", null, "CREATIVE", null)),
                response.groups().get(0).members());
        assertEquals(List.of(new Member("2", "Bruno", null, "LEADER", null), new Member("4", "Duarte", null, null, null)),
                response.groups().get(1).members());
        assertNull(response.groups().get(0).gradeAverage()); // nobody has grades yet
    }

    @Test
    @DisplayName("getDistribution returns 409 when the unit forms its groups by roles")
    void rolesConfiguration() {
        when(configurationService.getConfiguration(1L)).thenReturn(new GroupConfiguration(unit, 2, List.of("A", "B")));

        ResponseStatusException e = assertThrows(ResponseStatusException.class, () -> service.getDistribution(1L));

        assertEquals(HttpStatus.CONFLICT, e.getStatusCode());
        verifyNoInteractions(quizResultRepository);
    }

    @Test
    @DisplayName("getDistribution returns 400 when the unit has no students")
    void noStudents() {
        when(enrollmentService.getStudents(1L)).thenReturn(List.of());

        ResponseStatusException e = assertThrows(ResponseStatusException.class, () -> service.getDistribution(1L));

        assertEquals(HttpStatus.BAD_REQUEST, e.getStatusCode());
    }

    @Test
    @DisplayName("profilesOf keeps every profile tied in first place")
    void profilesWithTie() {
        List<QuizRole> answers = new ArrayList<>(Collections.nCopies(7, LEADER));
        answers.addAll(Collections.nCopies(7, CREATIVE));
        answers.addAll(Collections.nCopies(4, ANALYTICAL));

        assertEquals(EnumSet.of(LEADER, CREATIVE),
                ColdStartDistributionService.profilesOf(new QuizResult(student("1", "Ana"), answers)));
    }
}
