package com.studymatch.studymatch.service;

import com.studymatch.studymatch.dto.StudentRequest;
import com.studymatch.studymatch.model.Admin;
import com.studymatch.studymatch.model.Course;
import com.studymatch.studymatch.model.Student;
import com.studymatch.studymatch.model.Teacher;
import com.studymatch.studymatch.repository.AdminRepository;
import com.studymatch.studymatch.repository.CourseRepository;
import com.studymatch.studymatch.repository.StudentRepository;
import com.studymatch.studymatch.repository.TeacherRepository;
import com.studymatch.studymatch.dto.StudentImportRequest;
import org.mockito.ArgumentCaptor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.server.ResponseStatusException;
import static org.mockito.ArgumentMatchers.anyList;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class StudentServiceTest {

    private AdminRepository adminRepository;
    private TeacherRepository teacherRepository;

    private StudentRepository studentRepository;
    private CourseRepository courseRepository;
    private EnrollmentService enrollmentService;
    private StudentService service;
    private static final String PASSWORD = "Password123";
    // The course every request() sends; it exists in the mocked repository (the course is required, issue #106)
    private static final Course LEI = new Course(1L, "LEI", "Computer Engineering");

    @BeforeEach
    void setUp() {
        studentRepository = Mockito.mock(StudentRepository.class);
        courseRepository = Mockito.mock(CourseRepository.class);
        adminRepository = Mockito.mock(AdminRepository.class);
        teacherRepository = Mockito.mock(TeacherRepository.class);
        enrollmentService = Mockito.mock(EnrollmentService.class);
        // The real e-mail check, over the mocked repositories of the three kinds of account
        service = new StudentService(studentRepository, courseRepository,
                new AccountEmails(adminRepository, teacherRepository, studentRepository), enrollmentService);
        when(studentRepository.save(any(Student.class))).thenAnswer(inv -> inv.getArgument(0));
        when(courseRepository.findById(1L)).thenReturn(Optional.of(LEI));
    }

    /** A valid request in course 1 (LEI). */
    private static StudentRequest request(String number, String email) {
        return new StudentRequest(number, "Student " + number, email, null, 2024,
                new StudentRequest.CourseReference(1L), PASSWORD);
    }

    private static Student student(Long id, String number, String email) {
        return new Student(id, number, "Student " + number, email, 2024);
    }

    @Test
    @DisplayName("getAllStudents returns what the repository returns")
    void getAll() {
        List<Student> students = List.of(student(1L, "1", "a@x.pt"));
        when(studentRepository.findAll()).thenReturn(students);

        assertSame(students, service.getAllStudents());
    }

    @Test
    @DisplayName("getStudentById returns the student, or 404 when it does not exist")
    void getById() {
        Student s = student(1L, "1", "a@x.pt");
        when(studentRepository.findById(1L)).thenReturn(Optional.of(s));
        when(studentRepository.findById(99L)).thenReturn(Optional.empty());

        assertSame(s, service.getStudentById(1L));
        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> service.getStudentById(99L));
        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
    }

    @Test
    @DisplayName("createStudent trims the data, lowercases the e-mail, links the course and starts without id and average")
    void createStudent() {
        Course lei = new Course(3L, "LEI", "Computer Engineering");
        when(courseRepository.findById(3L)).thenReturn(Optional.of(lei));
        StudentRequest sent = new StudentRequest(" 2024001 ", " Ana Costa ", " Ana@StudyMatch.pt ",
                LocalDate.of(2004, 5, 1), 2024, new StudentRequest.CourseReference(3L), PASSWORD);

        Student created = service.createStudent(sent);

        assertNull(created.getIdStudent());
        assertEquals("2024001", created.getNumberStudent());
        assertEquals("Ana Costa", created.getNameStudent());
        assertEquals("ana@studymatch.pt", created.getEmailStudent());
        assertEquals(LocalDate.of(2004, 5, 1), created.getBirthday());
        assertSame(lei, created.getCourse());
        assertNull(created.getGradeAverage());
    }

    @Test
    @DisplayName("createStudent without course fails with 400 and the Portuguese message, and saves nothing")
    void createWithoutCourse() {
        // A valid student, except that no course is sent at all ("course" missing from the body)
        StudentRequest sent = new StudentRequest("1", "Student 1", "a@x.pt", null, 2024, null, PASSWORD);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> service.createStudent(sent));

        // 400 with the message the admin sees in the form
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        assertEquals("Indique o curso do estudante", ex.getReason());
        // Refused before anything is looked up or saved
        verifyNoInteractions(courseRepository);
        verify(studentRepository, never()).save(any());
    }

    @Test
    @DisplayName("createStudent with a course without id ({ \"course\": {} }) also fails with 400")
    void createWithEmptyCourse() {
        // The course object is sent, but without idCourse: for the service this is the same as no course
        StudentRequest sent = new StudentRequest("1", "Student 1", "a@x.pt", null, 2024,
                new StudentRequest.CourseReference(null), PASSWORD);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> service.createStudent(sent));

        // Same 400 and message as when the course is missing, and nothing is saved
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        assertEquals("Indique o curso do estudante", ex.getReason());
        verify(studentRepository, never()).save(any());
    }

    @Test
    @DisplayName("createStudent refuses a number or e-mail already in use (409)")
    void createDuplicates() {
        when(studentRepository.findByNumberStudent("1")).thenReturn(student(5L, "1", "other@x.pt"));
        ResponseStatusException byNumber = assertThrows(ResponseStatusException.class,
                () -> service.createStudent(request("1", "a@x.pt")));
        assertEquals(HttpStatus.CONFLICT, byNumber.getStatusCode());

        when(studentRepository.findByEmailStudent("a@x.pt")).thenReturn(student(5L, "9", "a@x.pt"));
        ResponseStatusException byEmail = assertThrows(ResponseStatusException.class,
                () -> service.createStudent(request("2", "a@x.pt")));
        assertEquals(HttpStatus.CONFLICT, byEmail.getStatusCode());
        verify(studentRepository, never()).save(any());
    }

    @Test
    @DisplayName("createStudent with a course that does not exist fails with 404")
    void createWithMissingCourse() {
        // Course 9 does not exist in the repository
        when(courseRepository.findById(9L)).thenReturn(Optional.empty());
        StudentRequest sent = new StudentRequest("1", "Student 1", "a@x.pt", null, 2024,
                new StudentRequest.CourseReference(9L), PASSWORD);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> service.createStudent(sent));

        // 404 (the course id was sent but is unknown), and the student is not saved
        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
        verify(studentRepository, never()).save(any());
    }

    @Test
    @DisplayName("updateStudent changes the data, keeps its own number/e-mail and keeps the average")
    void updateStudent() {
        Student stored = student(1L, "1", "a@x.pt");
        stored.setGradeAverage(13.0);
        when(studentRepository.findById(1L)).thenReturn(Optional.of(stored));
        when(studentRepository.findByNumberStudent("1")).thenReturn(stored);
        when(studentRepository.findByEmailStudent("a@x.pt")).thenReturn(stored);
        StudentRequest changes = new StudentRequest("1", "New name", "a@x.pt", null, 2022,
                new StudentRequest.CourseReference(1L));

        Student result = service.updateStudent(1L, changes);

        assertSame(stored, result);
        assertEquals("New name", result.getNameStudent());
        assertEquals(2022, result.getEnrollmentYear());
        assertEquals(13.0, result.getGradeAverage());
        assertSame(LEI, result.getCourse());
    }

    @Test
    @DisplayName("updateStudent without course fails with 400 and leaves the stored student unchanged")
    void updateWithoutCourse() {
        // Student 1 is stored in course LEI; the edit sends a new name but no course
        Student stored = student(1L, "1", "a@x.pt");
        stored.setCourse(LEI);
        when(studentRepository.findById(1L)).thenReturn(Optional.of(stored));
        StudentRequest changes = new StudentRequest("1", "New name", "a@x.pt", null, 2024, null);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> service.updateStudent(1L, changes));

        // 400 with the Portuguese message
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        assertEquals("Indique o curso do estudante", ex.getReason());
        // The course is checked before any field is copied, so the stored student keeps its name and course
        assertEquals("Student 1", stored.getNameStudent());
        assertSame(LEI, stored.getCourse());
    }

    @Test
    @DisplayName("updateStudent with a course that does not exist fails with 404 and leaves the student unchanged")
    void updateWithMissingCourse() {
        // Student 1 is stored in course LEI; the edit moves them to course 9, which does not exist
        Student stored = student(1L, "1", "a@x.pt");
        stored.setCourse(LEI);
        when(studentRepository.findById(1L)).thenReturn(Optional.of(stored));
        when(courseRepository.findById(9L)).thenReturn(Optional.empty());
        StudentRequest changes = new StudentRequest("1", "New name", "a@x.pt", null, 2024,
                new StudentRequest.CourseReference(9L));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> service.updateStudent(1L, changes));

        // 404, and the stored student keeps its name and its course
        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
        assertEquals("Student 1", stored.getNameStudent());
        assertSame(LEI, stored.getCourse());
    }

    @Test
    @DisplayName("updateStudent refuses a number used by another student and 404s for a missing student")
    void updateErrors() {
        when(studentRepository.findById(1L)).thenReturn(Optional.of(student(1L, "1", "a@x.pt")));
        when(studentRepository.findByNumberStudent("2")).thenReturn(student(2L, "2", "b@x.pt"));
        when(studentRepository.findById(99L)).thenReturn(Optional.empty());

        assertEquals(HttpStatus.CONFLICT, assertThrows(ResponseStatusException.class,
                () -> service.updateStudent(1L, request("2", "a@x.pt"))).getStatusCode());
        assertEquals(HttpStatus.NOT_FOUND, assertThrows(ResponseStatusException.class,
                () -> service.updateStudent(99L, request("3", "c@x.pt"))).getStatusCode());
    }

    @Test
    @DisplayName("createStudent refuses an e-mail already used by an administrator or a teacher (409)")
    void createWithEmailOfAnotherAccountType() {
        // a@x.pt belongs to an administrator: login would always enter as the admin
        when(adminRepository.findByEmailAdmin("a@x.pt")).thenReturn(new Admin(1L, "Admin", "a@x.pt", "hash"));
        ResponseStatusException byAdmin = assertThrows(ResponseStatusException.class,
                () -> service.createStudent(request("1", "a@x.pt")));
        // 409 saying which kind of account already has the e-mail
        assertEquals(HttpStatus.CONFLICT, byAdmin.getStatusCode());
        assertEquals("Já existe um administrador com o email a@x.pt", byAdmin.getReason());

        // b@x.pt belongs to a teacher
        when(teacherRepository.findByEmailTeacher("b@x.pt")).thenReturn(new Teacher(3L, "Rui", "b@x.pt"));
        ResponseStatusException byTeacher = assertThrows(ResponseStatusException.class,
                () -> service.createStudent(request("2", "b@x.pt")));
        assertEquals("Já existe um docente com o email b@x.pt", byTeacher.getReason());

        // In neither case is the student saved
        verify(studentRepository, never()).save(any());
    }

    @Test
    @DisplayName("setActive(false) deactivates the student, removes them from their units and keeps their data")
    void deactivate() {
        // Student 1 exists and is active (every student starts active)
        Student ana = student(1L, "2024001", "ana@x.pt");
        when(studentRepository.findById(1L)).thenReturn(Optional.of(ana));

        Student result = service.setActive(1L, false);

        // Inactive now; number, name and e-mail are not touched
        assertFalse(result.isActive());
        assertEquals("2024001", result.getNumberStudent());
        assertEquals("ana@x.pt", result.getEmailStudent());
        // She leaves every unit (the enrollment service keeps the history: preferences, quiz, grades)
        verify(enrollmentService).removeStudentFromAllUnits("2024001");
    }

    @Test
    @DisplayName("setActive(true) activates an inactive student again, without associating them with the units again")
    void activate() {
        // Student 1 was deactivated before
        Student ana = student(1L, "2024001", "ana@x.pt");
        ana.setActive(false);
        when(studentRepository.findById(1L)).thenReturn(Optional.of(ana));

        // Active again, so they can log in again
        assertTrue(service.setActive(1L, true).isActive());
        // The units are not touched: the administrator reactivates her in each unit
        verifyNoInteractions(enrollmentService);
    }

    @Test
    @DisplayName("Deactivating a student who is already inactive is not an error")
    void deactivateTwice() {
        // Student 1 is already inactive (e.g. the admin clicked twice)
        Student ana = student(1L, "2024001", "ana@x.pt");
        ana.setActive(false);
        when(studentRepository.findById(1L)).thenReturn(Optional.of(ana));

        // Nothing is thrown and the student stays inactive
        assertFalse(service.setActive(1L, false).isActive());
    }

    @Test
    @DisplayName("setActive returns 404 for a student that does not exist")
    void setActiveUnknownStudent() {
        // There is no student 99
        when(studentRepository.findById(99L)).thenReturn(Optional.empty());

        ResponseStatusException e = assertThrows(ResponseStatusException.class, () -> service.setActive(99L, false));

        assertEquals(HttpStatus.NOT_FOUND, e.getStatusCode());
    }

    @Test
    @DisplayName("isDeactivated is true only for an existing student who was deactivated")
    void isDeactivated() {
        // Student 1 is active, student 2 inactive, student 3 does not exist
        Student active = student(1L, "2024001", "ana@x.pt");
        Student inactive = student(2L, "2024002", "rui@x.pt");
        inactive.setActive(false);
        when(studentRepository.findById(1L)).thenReturn(Optional.of(active));
        when(studentRepository.findById(2L)).thenReturn(Optional.of(inactive));
        when(studentRepository.findById(3L)).thenReturn(Optional.empty());

        assertFalse(service.isDeactivated(1L));
        assertTrue(service.isDeactivated(2L));
        // A missing student is not "deactivated" (the security tests use a student id that is not in the database)
        assertFalse(service.isDeactivated(3L));
    }

    @Test
    @DisplayName("updateStudent refuses an inactive student with 409 and changes nothing")
    void updateInactiveStudent() {
        // Ana is inactive; the request tries to change her number and e-mail
        Student ana = student(1L, "2024001", "ana@x.pt");
        ana.setActive(false);
        when(studentRepository.findById(1L)).thenReturn(Optional.of(ana));

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.updateStudent(1L, request("2024999", "novo@x.pt")));

        // 409 with a message that says what to do
        assertEquals(HttpStatus.CONFLICT, e.getStatusCode());
        assertEquals("Não é possível editar um estudante inativo. Ative-o primeiro.", e.getReason());
        // Nothing changed
        assertEquals("2024001", ana.getNumberStudent());
        assertEquals("ana@x.pt", ana.getEmailStudent());
        assertNull(ana.getPasswordStudent());
    }

    private static StudentImportRequest.Row importRow(int line, String number, String email, Long idCourse) {
        return new StudentImportRequest.Row(line, new StudentRequest(number, "Aluno " + number, email, null, 2024,
                new StudentRequest.CourseReference(idCourse)));
    }

    @Test
    @DisplayName("importStudents creates every student in one save, with the shared password encrypted")
    void importAllValid() {
        // Two valid students of course 1; saveAll returns what it gets
        when(studentRepository.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));

        int created = service.importStudents(new StudentImportRequest(PASSWORD, List.of(
                importRow(2, "A1", "a1@x.pt", 1L), importRow(3, "A2", "a2@x.pt", 1L))));

        // Both are created in a single saveAll, with the shared password stored encoded, not as typed
        assertEquals(2, created);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Student>> saved = ArgumentCaptor.forClass(List.class);
        verify(studentRepository, times(1)).saveAll(saved.capture());
        assertEquals(2, saved.getValue().size());
        assertNotEquals(PASSWORD, saved.getValue().get(0).getPasswordStudent());
    }

    @Test
    @DisplayName("importStudents with invalid rows creates nothing and lists every bad line")
    void importWithInvalidRows() {
        // line 3: course that does not exist; line 4: number repeated in the file; line 5: invalid e-mail
        StudentImportRequest request = new StudentImportRequest(PASSWORD, List.of(
                importRow(2, "A1", "a1@x.pt", 1L),
                importRow(3, "A2", "a2@x.pt", 999L),
                importRow(4, "A1", "a3@x.pt", 1L),
                importRow(5, "A4", "email-invalido", 1L)));

        InvalidStudentImportException ex = assertThrows(InvalidStudentImportException.class,
                () -> service.importStudents(request));

        // The three bad lines are listed, and the valid line 2 is not created either
        assertEquals(List.of(3, 4, 5), ex.getErrors().stream().map(error -> error.line()).toList());
        // The invalid e-mail is reported with the column name of the file, not the Java field name
        assertEquals("Dados inválidos nos campos: email", ex.getErrors().get(2).message());
        verify(studentRepository, never()).saveAll(any());
    }

    @Test
    @DisplayName("importStudents refuses an e-mail already used by another kind of account (a teacher)")
    void importEmailOfAnotherAccount() {
        // b@x.pt belongs to teacher Rui
        when(teacherRepository.findByEmailTeacher("b@x.pt")).thenReturn(new Teacher(3L, "Rui", "b@x.pt"));

        InvalidStudentImportException ex = assertThrows(InvalidStudentImportException.class,
                () -> service.importStudents(new StudentImportRequest(PASSWORD,
                        List.of(importRow(2, "A1", "b@x.pt", 1L)))));

        // Line 2 is refused and nobody is created
        assertEquals(1, ex.getErrors().size());
        assertEquals(2, ex.getErrors().get(0).line());
        verify(studentRepository, never()).saveAll(any());
    }

    @Test
    @DisplayName("importStudents refuses an empty list, a short password and a number already in the database")
    void importRefusals() {
        // An empty file: 400
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ResponseStatusException.class,
                () -> service.importStudents(new StudentImportRequest(PASSWORD, List.of()))).getStatusCode());
        // A valid student but a password that breaks the password policy: 400
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ResponseStatusException.class,
                () -> service.importStudents(new StudentImportRequest("curta",
                        List.of(importRow(2, "A1", "a1@x.pt", 1L))))).getStatusCode());

        // Number A1 already belongs to another student in the database: its line is refused
        when(studentRepository.findByNumberStudent("A1"))
                .thenReturn(new Student(5L, "A1", "Outro Aluno", "outro@x.pt", 2024));
        InvalidStudentImportException ex = assertThrows(InvalidStudentImportException.class,
                () -> service.importStudents(new StudentImportRequest(PASSWORD,
                        List.of(importRow(2, "A1", "a1@x.pt", 1L)))));
        assertEquals(1, ex.getErrors().size());
        // In none of the cases is anything saved
        verify(studentRepository, never()).saveAll(any());
    }

    @Test
    @DisplayName("importStudents refuses the same e-mail twice in the file, even with different capitals")
    void importRepeatedEmailInFile() {
        // Lines 2 and 3 have different numbers but the same e-mail: line 3 writes it in capitals,
        // and e-mails are stored in lowercase, so both are the same account
        StudentImportRequest request = new StudentImportRequest(PASSWORD, List.of(
                importRow(2, "A1", "ana@x.pt", 1L),
                importRow(3, "A2", "ANA@x.pt", 1L)));

        InvalidStudentImportException ex = assertThrows(InvalidStudentImportException.class,
                () -> service.importStudents(request));

        // Only line 3 is wrong (line 2 was the first to use the e-mail), and the message names the e-mail
        assertEquals(1, ex.getErrors().size());
        assertEquals(3, ex.getErrors().get(0).line());
        assertEquals("O email ana@x.pt está repetido no ficheiro", ex.getErrors().get(0).message());
        // All or nothing: the valid line 2 is not created either
        verify(studentRepository, never()).saveAll(any());
    }

    @Test
    @DisplayName("importStudents refuses a file with more students than the maximum, before checking any row")
    void importTooManyRows() {
        // MAX_IMPORT_SIZE + 1 rows (501); the rows are valid, so the only problem is the size
        StudentImportRequest.Row row = importRow(2, "A1", "a1@x.pt", 1L);
        List<StudentImportRequest.Row> rows = Collections.nCopies(StudentService.MAX_IMPORT_SIZE + 1, row);

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.importStudents(new StudentImportRequest(PASSWORD, rows)));

        // 400 with the limit in the message, and nothing is saved
        assertEquals(HttpStatus.BAD_REQUEST, e.getStatusCode());
        assertEquals("Cada importação aceita no máximo 500 estudantes", e.getReason());
        verify(studentRepository, never()).saveAll(any());
    }

    @Test
    @DisplayName("importStudents treats a missing body or missing rows as errors instead of crashing")
    void importMissingData() {
        // No body at all, and a body without the list of students: both mean an empty file (400)
        assertEquals("O ficheiro não tem estudantes", assertThrows(ResponseStatusException.class,
                () -> service.importStudents(null)).getReason());
        assertEquals("O ficheiro não tem estudantes", assertThrows(ResponseStatusException.class,
                () -> service.importStudents(new StudentImportRequest(PASSWORD, null))).getReason());

        // Row 1 is missing completely; row 2 has neither its line number nor the student's data
        List<StudentImportRequest.Row> rows = new ArrayList<>();
        rows.add(null);
        rows.add(new StudentImportRequest.Row(null, null));
        InvalidStudentImportException ex = assertThrows(InvalidStudentImportException.class,
                () -> service.importStudents(new StudentImportRequest(PASSWORD, rows)));

        // Without a line number, each error uses the line of the file the row would be on
        // (position + 2, because line 1 is the header): lines 2 and 3, both "Dados em falta"
        assertEquals(List.of(2, 3), ex.getErrors().stream().map(error -> error.line()).toList());
        assertTrue(ex.getErrors().stream().allMatch(error -> error.message().equals("Dados em falta")));
        verify(studentRepository, never()).saveAll(any());
    }

    @Test
    @DisplayName("updateStudent with a new password stores it encrypted; without one, keeps the old password")
    void updateStudentPassword() {
        // Ana exists with an old (already encrypted) password
        Student ana = student(1L, "1", "a@x.pt");
        ana.setPasswordStudent("old-hash");
        when(studentRepository.findById(1L)).thenReturn(Optional.of(ana));
        when(studentRepository.findByNumberStudent("1")).thenReturn(ana);
        when(studentRepository.findByEmailStudent("a@x.pt")).thenReturn(ana);

        // Edit with a new valid password: it is stored encrypted (BCrypt), never as typed
        service.updateStudent(1L, request("1", "a@x.pt"));
        assertNotEquals(PASSWORD, ana.getPasswordStudent());
        assertTrue(new BCryptPasswordEncoder()
                .matches(PASSWORD, ana.getPasswordStudent()));

        // Edit without a password: the password stays the one set in the previous edit
        String hashAfterFirstEdit = ana.getPasswordStudent();
        service.updateStudent(1L, new StudentRequest("1", "Ana", "a@x.pt", null, 2024,
                new StudentRequest.CourseReference(1L)));
        assertEquals(hashAfterFirstEdit, ana.getPasswordStudent());
    }
}
