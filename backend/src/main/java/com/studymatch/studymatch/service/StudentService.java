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
    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    /**
     * Receives the repositories used to read and save students and to look up their course, and the check
     * that keeps e-mails unique across every kind of account.
     */
    public StudentService(StudentRepository studentRepository, CourseRepository courseRepository,
                          AccountEmails accountEmails) {
        this.studentRepository = studentRepository;
        this.courseRepository = courseRepository;
        this.accountEmails = accountEmails;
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
     */
    @Transactional
    public Student updateStudent(Long id, StudentRequest updatedStudent) {
        Student student = findStudentOrThrow(id);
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
