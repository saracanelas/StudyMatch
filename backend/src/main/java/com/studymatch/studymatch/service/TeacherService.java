package com.studymatch.studymatch.service;

import com.studymatch.studymatch.dto.CurricularUnitResponse;
import com.studymatch.studymatch.dto.TeacherRequest;
import com.studymatch.studymatch.dto.TeacherResponse;
import com.studymatch.studymatch.model.CurricularUnit;
import com.studymatch.studymatch.model.Teacher;
import com.studymatch.studymatch.repository.CurricularUnitRepository;
import com.studymatch.studymatch.repository.TeacherRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class TeacherService {

    private final TeacherRepository teacherRepository;
    private final CurricularUnitRepository curricularUnitRepository;

    /**
     * Receives the repositories used to read and save teachers and to look up their curricular units.
     */
    public TeacherService(TeacherRepository teacherRepository, CurricularUnitRepository curricularUnitRepository) {
        this.teacherRepository = teacherRepository;
        this.curricularUnitRepository = curricularUnitRepository;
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
     * Returns the curricular units taught by the teacher with the given id, or 404 if the teacher does not exist.
     */
    @Transactional(readOnly = true)
    public List<CurricularUnitResponse> getTeacherUnits(Long id) {
        return findTeacherOrThrow(id).getCurricularUnits().stream().map(CurricularUnitResponse::from).toList();
    }

    /**
     * Replaces the curricular units of a teacher with the given list of unit ids,
     * adding the new ones and removing the ones that are no longer wanted.
     * Repeated ids are counted once, so a unit is never associated twice with the same teacher.
     */
    @Transactional
    public TeacherResponse setTeacherUnits(Long id, List<Long> unitIds) {
        if (unitIds.stream().anyMatch(Objects::isNull)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A lista de UCs contém um id inválido");
        }
        Teacher teacher = findTeacherOrThrow(id);

        Set<Long> wantedUnitIds = new HashSet<>(unitIds);
        List<CurricularUnit> wantedUnits = curricularUnitRepository.findAllById(wantedUnitIds);
        if (wantedUnits.size() != wantedUnitIds.size()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Uma ou mais UCs indicadas não existem");
        }

        teacher.getCurricularUnits().removeIf(unit -> !wantedUnitIds.contains(unit.getIdUnit()));

        Set<Long> currentUnitIds = teacher.getCurricularUnits().stream()
                .map(CurricularUnit::getIdUnit)
                .collect(Collectors.toSet());
        wantedUnits.stream()
                .filter(unit -> !currentUnitIds.contains(unit.getIdUnit()))
                .forEach(teacher.getCurricularUnits()::add);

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