package com.studymatch.studymatch.service;

import com.studymatch.studymatch.dto.StudentRequest;
import com.studymatch.studymatch.model.Course;
import com.studymatch.studymatch.model.Student;
import com.studymatch.studymatch.repository.CourseRepository;
import com.studymatch.studymatch.repository.StudentRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.util.List;

@Service
public class StudentService {

    private final StudentRepository studentRepository;
    private final CourseRepository courseRepository;
    private final AccountEmails accountEmails;
    private final EnrollmentService enrollmentService;
    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    /**
     * Receives the repositories used to read and save students and to look up their course, the check
     * that keeps e-mails unique across every kind of account, and the enrollment service used to remove a
     * deactivated student from their units.
     */
    public StudentService(StudentRepository studentRepository, CourseRepository courseRepository,
                          AccountEmails accountEmails, EnrollmentService enrollmentService) {
        this.studentRepository = studentRepository;
        this.courseRepository = courseRepository;
        this.accountEmails = accountEmails;
        this.enrollmentService = enrollmentService;
    }

    /**
     * Returns every student in the database.
     */
    @Transactional(readOnly = true)
    public List<Student> getAllStudents() {
        return studentRepository.findAll();
    }

    /**
     * Returns the student with the given id, or 404 if it does not exist.
     */
    @Transactional(readOnly = true)
    public Student getStudentById(Long id) {
        return findStudentOrThrow(id);
    }

    /**
     * Saves a new student, refusing it without a course (400), if the student number or e-mail is already in use
     * (409) or if the indicated course does not exist (404). The grade average starts empty.
     */
    @Transactional
    public Student createStudent(StudentRequest newStudent) {
        String password = PasswordPolicy.validated(newStudent.password());   // 400 se faltar/curta
        Student student = new Student();
        copyFields(newStudent, student, null);
        student.setPasswordStudent(passwordEncoder.encode(password));
        return studentRepository.save(student);
    }

    /**
     * Changes the data of an existing student, keeping student numbers and e-mails unique. The course is
     * required here too (400 without it, 404 if it does not exist).
     * The grade average is not changed here: it only depends on the grades.
     * An inactive student cannot be edited (409): they must be activated first.
     */
    @Transactional
    public Student updateStudent(Long id, StudentRequest updatedStudent) {
        Student student = findStudentOrThrow(id);
        if (!student.isActive()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Não é possível editar um estudante inativo. Ative-o primeiro.");
        }
        String newPassword = PasswordPolicy.isProvided(updatedStudent.password())
                ? PasswordPolicy.validated(updatedStudent.password())
                : null;
        copyFields(updatedStudent, student, id);
        if (newPassword != null) {
            student.setPasswordStudent(passwordEncoder.encode(newPassword));
        }
        return student;
    }

    /**
     * Administrator: activates (true) or deactivates (false) a student.
     * Deactivating removes the student from every unit they are associated with (as removing them from each unit
     * does: they leave the saved groups too); the student can no longer log in, and a session they already had
     * stops working on the next request. The history is kept: grades, quiz answers and role preferences.
     * Activating lets them log in again, but does not associate them with the units again: the administrator
     * reactivates them in each unit, where they get back their preference and, if it still exists, their group.
     * Repeating the same action changes nothing (it is not an error).
     *
     * @throws ResponseStatusException 404 if the student does not exist
     */
    @Transactional
    public Student setActive(Long id, boolean active) {
        Student student = findStudentOrThrow(id);
        student.setActive(active);
        if (!active) {
            enrollmentService.removeStudentFromAllUnits(student.getNumberStudent());
        }
        return student; // saved automatically when the transaction ends
    }

    /**
     * Returns true if the student with the given id exists and was deactivated. Used on every request of a
     * student's session, so a student deactivated while logged in is stopped straight away.
     */
    @Transactional(readOnly = true)
    public boolean isDeactivated(Long id) {
        return studentRepository.findById(id).map(student -> !student.isActive()).orElse(false);
    }

    /**
     * Copies the editable fields from `source` to `target` after checking that the number and e-mail
     * are not used by another student (`ownId` is the id of the student being edited, or null).
     */
    private void copyFields(StudentRequest source, Student target, Long ownId) {
        // Checked first, so nothing is changed when the course is missing or does not exist
        Course course = findCourse(source.idCourse());
        String number = source.numberStudent().trim();

        Student sameNumber = studentRepository.findByNumberStudent(number);
        if (sameNumber != null && !sameNumber.getIdStudent().equals(ownId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Já existe um estudante com o número " + number);
        }
        // Unique across administrators, teachers and students (issue #107)
        String email = accountEmails.checkAvailable(source.emailStudent(), AccountEmails.AccountType.STUDENT, ownId);

        target.setNumberStudent(number);
        target.setNameStudent(source.nameStudent().trim());
        target.setEmailStudent(email);
        target.setBirthday(source.birthday());
        target.setEnrollmentYear(source.enrollmentYear());
        target.setCourse(course);
    }

    /**
     * Returns the stored course with the id sent by the client: 400 if none was sent (the course is required,
     * issue #106), 404 if it does not exist.
     */
    private Course findCourse(Long idCourse) {
        if (idCourse == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Indique o curso do estudante");
        }
        return courseRepository.findById(idCourse)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Curso " + idCourse + " não encontrado"));
    }

    /**
     * Looks up a student by id and fails with 404 when it is missing.
     */
    private Student findStudentOrThrow(Long id) {
        return studentRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Estudante " + id + " não encontrado"));
    }

}
