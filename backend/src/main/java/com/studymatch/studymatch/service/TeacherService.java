package com.studymatch.studymatch.service;

import com.studymatch.studymatch.dto.TeacherRequest;
import com.studymatch.studymatch.dto.TeacherResponse;
import com.studymatch.studymatch.model.Teacher;
import com.studymatch.studymatch.repository.TeacherRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Locale;

@Service
public class TeacherService {

    private final TeacherRepository teacherRepository;

    /**
     * Receives the repository used to read and save teachers.
     */
    public TeacherService(TeacherRepository teacherRepository) {
        this.teacherRepository = teacherRepository;
    }

    /**
     * Returns every teacher in the database.
     */
    @Transactional(readOnly = true)
    public List<TeacherResponse> getAllTeachers() {
        return teacherRepository.findAll().stream().map(TeacherResponse::from).toList();
    }

    /**
     * Returns the teacher with the given id, or 404 if it does not exist.
     */
    @Transactional(readOnly = true)
    public TeacherResponse getTeacherById(Long id) {
        return TeacherResponse.from(findTeacherOrThrow(id));
    }

    /**
     * Saves a new teacher, refusing it if the e-mail is already in use.
     */
    @Transactional
    public TeacherResponse createTeacher(TeacherRequest newTeacher) {
        Teacher teacher = new Teacher();
        copyFields(newTeacher, teacher, null);
        return TeacherResponse.from(teacherRepository.save(teacher));
    }

    /**
     * Changes the name and e-mail of an existing teacher, keeping e-mails unique.
     */
    @Transactional
    public TeacherResponse updateTeacher(Long id, TeacherRequest updatedTeacher) {
        Teacher teacher = findTeacherOrThrow(id);
        copyFields(updatedTeacher, teacher, id);
        return TeacherResponse.from(teacher); // saved automatically when the transaction ends
    }

    /**
     * Copies the editable fields from `source` to `target` after checking that the e-mail
     * is not used by another teacher (`ownId` is the id of the teacher being edited, or null).
     */
    private void copyFields(TeacherRequest source, Teacher target, Long ownId) {
        String email = source.emailTeacher().trim().toLowerCase(Locale.ROOT);

        Teacher sameEmail = teacherRepository.findByEmailTeacher(email);
        if (sameEmail != null && !sameEmail.getIdTeacher().equals(ownId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Já existe um docente com o email " + email);
        }

        target.setNameTeacher(source.nameTeacher().trim());
        target.setEmailTeacher(email);
    }

    /**
     * Looks up a teacher by id and fails with 404 when it is missing.
     */
    private Teacher findTeacherOrThrow(Long id) {
        return teacherRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Docente " + id + " não encontrado"));
    }
}