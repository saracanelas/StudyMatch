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
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class TeacherService {

    private final TeacherRepository teacherRepository;
    private final CurricularUnitRepository curricularUnitRepository;
    private final AccountEmails accountEmails;
    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    /**
     * Receives the repositories used to read and save teachers and to look up their curricular units, and the
     * check that keeps e-mails unique across every kind of account.
     */
    public TeacherService(TeacherRepository teacherRepository, CurricularUnitRepository curricularUnitRepository,
                          AccountEmails accountEmails) {
        this.teacherRepository = teacherRepository;
        this.curricularUnitRepository = curricularUnitRepository;
        this.accountEmails = accountEmails;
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
     * Saves a new teacher, refusing it if the e-mail is already in use, and, when {@code unitIds}
     * is given, associates the units they teach in the same transaction.
     * Everything is validated before saving, so on error no teacher is created.
     */
    @Transactional
    public TeacherResponse createTeacher(TeacherRequest newTeacher) {
        String email = checkedEmail(newTeacher, null);
        String password = PasswordPolicy.validated(newTeacher.password());
        List<CurricularUnit> wantedUnits = newTeacher.unitIds() == null
                ? List.of()
                : findUnitsOrThrow(newTeacher.unitIds());

        Teacher teacher = new Teacher();
        teacher.setNameTeacher(newTeacher.nameTeacher().trim());
        teacher.setEmailTeacher(email);
        teacher.setPasswordTeacher(passwordEncoder.encode(password));
        replaceUnits(teacher, wantedUnits);
        return TeacherResponse.from(teacherRepository.save(teacher));
    }

    /**
     * Changes the name and e-mail of an existing teacher, keeping e-mails unique, and, when
     * {@code unitIds} is given, replaces the units they teach in the same transaction.
     * Everything is validated before anything changes, so on error the teacher is left untouched.
     * An inactive teacher cannot be edited (409): they must be activated first.
     */
    @Transactional
    public TeacherResponse updateTeacher(Long id, TeacherRequest updatedTeacher) {
        Teacher teacher = findTeacherOrThrow(id);
        checkActive(teacher);
        String newPassword = PasswordPolicy.isProvided(updatedTeacher.password())
                ? PasswordPolicy.validated(updatedTeacher.password())
                : null;
        String email = checkedEmail(updatedTeacher, id);
        List<CurricularUnit> wantedUnits = updatedTeacher.unitIds() == null
                ? null
                : findUnitsOrThrow(updatedTeacher.unitIds());

        teacher.setNameTeacher(updatedTeacher.nameTeacher().trim());
        teacher.setEmailTeacher(email);
        if (newPassword != null) {
            teacher.setPasswordTeacher(passwordEncoder.encode(newPassword));
        }
        if (wantedUnits != null) {
            replaceUnits(teacher, wantedUnits);
        }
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
     * An inactive teacher cannot be given units (409): they must be activated first.
     */
    @Transactional
    public TeacherResponse setTeacherUnits(Long id, List<Long> unitIds) {
        checkNoNullIds(unitIds);
        Teacher teacher = findTeacherOrThrow(id);
        checkActive(teacher);
        replaceUnits(teacher, findUnitsOrThrow(unitIds));
        return TeacherResponse.from(teacher); // saved automatically when the transaction ends
    }

    /**
     * Administrator: activates (true) or deactivates (false) a teacher.
     * Deactivating removes every unit the teacher teaches (the administrator must associate them with another
     * teacher); the teacher can no longer log in, and a session they already had stops working on the next request.
     * Activating lets them log in again, but the units do not come back: they return with no units.
     * Repeating the same action changes nothing (it is not an error).
     *
     * @throws ResponseStatusException 404 if the teacher does not exist
     */
    @Transactional
    public TeacherResponse setActive(Long id, boolean active) {
        Teacher teacher = findTeacherOrThrow(id);
        teacher.setActive(active);
        if (!active) {
            teacher.getCurricularUnits().clear();
        }
        return TeacherResponse.from(teacher); // saved automatically when the transaction ends
    }

    /**
     * Fails with 409 if the teacher is inactive, as an inactive teacher cannot be edited.
     */
    private void checkActive(Teacher teacher) {
        if (!teacher.isActive()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Não é possível editar um docente inativo. Ative-o primeiro.");
        }
    }

    /**
     * Returns true if the teacher with the given id exists and was deactivated. Used on every request of a teacher's
     * session, so a teacher deactivated while logged in is stopped straight away.
     */
    @Transactional(readOnly = true)
    public boolean isDeactivated(Long id) {
        return teacherRepository.findById(id).map(teacher -> !teacher.isActive()).orElse(false);
    }

    /**
     * Fails with 400 if the list of unit ids contains a null id.
     */
    private void checkNoNullIds(List<Long> unitIds) {
        if (unitIds.stream().anyMatch(Objects::isNull)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A lista de UCs contém um id inválido");
        }
    }

    /**
     * Loads the units with the given ids (repeated ids count once), or fails with 400 for a null id
     * and 404 if any unit is missing.
     */
    private List<CurricularUnit> findUnitsOrThrow(List<Long> unitIds) {
        checkNoNullIds(unitIds);
        Set<Long> wantedUnitIds = new HashSet<>(unitIds);
        List<CurricularUnit> wantedUnits = curricularUnitRepository.findAllById(wantedUnitIds);
        if (wantedUnits.size() != wantedUnitIds.size()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Uma ou mais UCs indicadas não existem");
        }
        return wantedUnits;
    }

    /**
     * Makes the units taught by the teacher exactly the given ones, without duplicating any.
     */
    private void replaceUnits(Teacher teacher, List<CurricularUnit> wantedUnits) {
        Set<Long> wantedUnitIds = wantedUnits.stream()
                .map(CurricularUnit::getIdUnit)
                .collect(Collectors.toSet());
        teacher.getCurricularUnits().removeIf(unit -> !wantedUnitIds.contains(unit.getIdUnit()));

        Set<Long> currentUnitIds = teacher.getCurricularUnits().stream()
                .map(CurricularUnit::getIdUnit)
                .collect(Collectors.toSet());
        wantedUnits.stream()
                .filter(unit -> !currentUnitIds.contains(unit.getIdUnit()))
                .forEach(teacher.getCurricularUnits()::add);
    }

    /**
     * Returns the e-mail of `source` normalized (trimmed, lower case), or fails with 409 if another account
     * (administrator, teacher or student) already uses it (`ownId` is the id of the teacher being edited, or null).
     */
    private String checkedEmail(TeacherRequest source, Long ownId) {
        return accountEmails.checkAvailable(source.emailTeacher(), AccountEmails.AccountType.TEACHER, ownId);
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