package com.studymatch.studymatch.service;

import com.studymatch.studymatch.dto.CourseRequest;
import com.studymatch.studymatch.dto.CourseResponse;
import com.studymatch.studymatch.model.Course;
import com.studymatch.studymatch.model.CurricularUnit;
import com.studymatch.studymatch.repository.CourseRepository;
import com.studymatch.studymatch.repository.CurricularUnitRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class CourseService {

    private final CourseRepository courseRepository;
    private final CurricularUnitRepository curricularUnitRepository;

    /**
     * Receives the repositories used to read and save courses and curricular units.
     */
    public CourseService(CourseRepository courseRepository, CurricularUnitRepository curricularUnitRepository) {
        this.courseRepository = courseRepository;
        this.curricularUnitRepository = curricularUnitRepository;
    }

    /**
     * Returns every course in the database.
     */
    @Transactional(readOnly = true)
    public List<CourseResponse> getAllCourses() {
        return courseRepository.findAll().stream().map(CourseResponse::from).toList();
    }

    /**
     * Returns the course with the given id, or 404 if it does not exist.
     */
    @Transactional(readOnly = true)
    public CourseResponse getCourseById(Long id) {
        return CourseResponse.from(findCourseOrThrow(id));
    }

    /**
     * Saves a new course, refusing it if another course already uses the same code, and, when
     * {@code unitIds} is given, associates its curricular units in the same transaction.
     * Everything is validated before saving, so on error no course is created.
     */
    @Transactional
    public CourseResponse createCourse(CourseRequest newCourse) {
        if (courseRepository.findByCodeCourse(newCourse.codeCourse()) != null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Já existe um curso com o código " + newCourse.codeCourse());
        }
        List<CurricularUnit> wantedUnits = newCourse.unitIds() == null
                ? List.of()
                : findUnitsOrThrow(newCourse.unitIds());

        Course course = new Course(null, newCourse.codeCourse(), newCourse.nameCourse());
        replaceUnits(course, wantedUnits);
        return CourseResponse.from(courseRepository.save(course));
    }

    /**
     * Changes the code and name of an existing course, keeping codes unique, and, when
     * {@code unitIds} is given, replaces its curricular units in the same transaction.
     * Everything is validated before anything changes, so on error the course is left untouched.
     */
    @Transactional
    public CourseResponse updateCourse(Long id, CourseRequest updatedCourse) {
        Course course = findCourseOrThrow(id);
        Course courseWithSameCode = courseRepository.findByCodeCourse(updatedCourse.codeCourse());
        if (courseWithSameCode != null && !courseWithSameCode.getIdCourse().equals(id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Já existe um curso com o código " + updatedCourse.codeCourse());
        }
        List<CurricularUnit> wantedUnits = updatedCourse.unitIds() == null
                ? null
                : findUnitsOrThrow(updatedCourse.unitIds());

        course.setCodeCourse(updatedCourse.codeCourse());
        course.setNameCourse(updatedCourse.nameCourse());
        if (wantedUnits != null) {
            replaceUnits(course, wantedUnits);
        }
        return CourseResponse.from(course); // saved automatically when the transaction ends
    }

    /**
     * Replaces the curricular units of a course with the given list of unit ids,
     * adding the new ones and removing the ones that are no longer wanted.
     */
    @Transactional
    public CourseResponse setCourseUnits(Long id, List<Long> unitIds) {
        Course course = findCourseOrThrow(id);
        replaceUnits(course, findUnitsOrThrow(unitIds));
        return CourseResponse.from(course);
    }

    /**
     * Loads the units with the given ids (repeated ids count once), or fails with 400 for a null id
     * and 404 if any unit is missing.
     */
    private List<CurricularUnit> findUnitsOrThrow(List<Long> unitIds) {
        if (unitIds.stream().anyMatch(Objects::isNull)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A lista de UCs contém um id inválido");
        }
        Set<Long> wantedUnitIds = new HashSet<>(unitIds);
        List<CurricularUnit> wantedUnits = curricularUnitRepository.findAllById(wantedUnitIds);
        if (wantedUnits.size() != wantedUnitIds.size()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Uma ou mais UCs indicadas não existem");
        }
        return wantedUnits;
    }

    /**
     * Makes the units of the course exactly the given ones, on both sides of the relation.
     */
    private void replaceUnits(Course course, List<CurricularUnit> wantedUnits) {
        Set<Long> wantedUnitIds = wantedUnits.stream()
                .map(CurricularUnit::getIdUnit)
                .collect(Collectors.toSet());

        course.getCurricularUnits().stream()
                .filter(unit -> !wantedUnitIds.contains(unit.getIdUnit()))
                .toList()
                .forEach(course::removeCurricularUnit);

        Set<Long> currentUnitIds = course.getCurricularUnits().stream()
                .map(CurricularUnit::getIdUnit)
                .collect(Collectors.toSet());
        wantedUnits.stream()
                .filter(unit -> !currentUnitIds.contains(unit.getIdUnit()))
                .forEach(course::addCurricularUnit);
    }

    /**
     * Looks up a course by id and fails with 404 when it is missing.
     */
    private Course findCourseOrThrow(Long id) {
        return courseRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Curso " + id + " não encontrado"));
    }
}
