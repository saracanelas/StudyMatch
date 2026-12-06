package com.studymatch.studymatch;

import com.studymatch.studymatch.model.Student;
import com.studymatch.studymatch.repository.CourseRepository;
import com.studymatch.studymatch.repository.CurricularUnitRepository;
import com.studymatch.studymatch.repository.GroupAssignmentRepository;
import com.studymatch.studymatch.repository.GroupConfigurationRepository;
import com.studymatch.studymatch.repository.GroupRepository;
import com.studymatch.studymatch.repository.QuizResultRepository;
import com.studymatch.studymatch.service.ColdStartDistributionService;
import com.studymatch.studymatch.service.EnrollmentService;
import com.studymatch.studymatch.service.GroupConfigurationService;
import com.studymatch.studymatch.service.GroupService;
import com.studymatch.studymatch.service.RoleDistributionService;
import com.studymatch.studymatch.service.StudentService;
import com.studymatch.studymatch.service.TeacherService;
import com.studymatch.studymatch.repository.RolePreferenceRepository;
import com.studymatch.studymatch.repository.StudentCurricularUnitRepository;
import com.studymatch.studymatch.repository.StudentRepository;
import com.studymatch.studymatch.repository.TeacherRepository;
import com.studymatch.studymatch.repository.UnitEnrollmentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Checks what {@link DataSeeder#run} logs, with the repositories mocked, and that it never stops the application.
 */
@ExtendWith(OutputCaptureExtension.class)
class DataSeederRunTest {

    private StudentRepository studentRepository;
    private CurricularUnitRepository unitRepository;
    private DataSeeder seeder;

    @BeforeEach
    void setUp() {
        studentRepository = mock(StudentRepository.class);
        unitRepository = mock(CurricularUnitRepository.class);
        PlatformTransactionManager transactionManager = mock(PlatformTransactionManager.class);
        when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());

        seeder = new DataSeeder(mock(CourseRepository.class), unitRepository, mock(TeacherRepository.class),
                studentRepository, mock(StudentCurricularUnitRepository.class), mock(UnitEnrollmentRepository.class),
                mock(GroupAssignmentRepository.class), mock(GroupConfigurationRepository.class),
                mock(RolePreferenceRepository.class), mock(GroupRepository.class), mock(QuizResultRepository.class),
                mock(GroupConfigurationService.class), mock(GroupService.class), mock(RoleDistributionService.class),
                mock(ColdStartDistributionService.class), mock(EnrollmentService.class), mock(StudentService.class),
                mock(TeacherService.class), transactionManager);
    }

    @Test
    @DisplayName("when the data is already there, nothing is inserted")
    void alreadySeeded(CapturedOutput output) {
        when(studentRepository.findByNumberStudent(DataSeeder.MARKER_STUDENT_NUMBER)).thenReturn(new Student());

        seeder.run(null);

        verifyNoInteractions(unitRepository);
        assertTrue(output.getOut().contains("os dados de teste já lá estavam"));
    }

    @Test
    @DisplayName("a clash with existing codes or e-mails is logged as such, without stopping the application")
    void duplicateDataIsLoggedAsClash(CapturedOutput output) {
        when(studentRepository.findByNumberStudent(any()))
                .thenThrow(new DataIntegrityViolationException("Duplicate entry 'LEI'"));

        assertDoesNotThrow(() -> seeder.run(null));

        assertTrue(output.getOut().contains("mesmos códigos ou emails"));
    }

    @Test
    @DisplayName("any other database error is logged with its cause, not as a clash")
    void otherErrorIsNotLoggedAsClash(CapturedOutput output) {
        when(studentRepository.findByNumberStudent(any()))
                .thenThrow(new DataAccessResourceFailureException("Communications link failure"));

        assertDoesNotThrow(() -> seeder.run(null));

        assertTrue(output.getOut().contains("erro na base de dados"));
        assertTrue(output.getOut().contains("Communications link failure"));
        assertFalse(output.getOut().contains("mesmos códigos ou emails"));
    }
}
