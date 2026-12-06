const BASE_URL = "/api"; // Vite forwards /api to the backend (see vite.config.js)

// Function that handles an expired session (registered by App.jsx)
let sessionExpiredHandler = null;

/** Registers what to do when the server answers 401 (session expired or missing). */
export function setSessionExpiredHandler(handler) {
    sessionExpiredHandler = handler;
}

/** fetch for the API: sends the session cookie and, on 401, calls the session expired handler. */
async function fetchApi(path, options) {
    const response = await fetch(`${BASE_URL}${path}`, {
        credentials: "same-origin",
        ...options,
    });
    if (response.status === 401 && sessionExpiredHandler) {
        sessionExpiredHandler();
    }
    return response;
}

// ---------- Conversions between the backend JSON and the shapes used by the pages ----------

/** Course: { id, name, code, unitIds }. */
const courseFromApi = (course) => ({
    id: course.idCourse,
    name: course.nameCourse,
    code: course.codeCourse,
    unitIds: (course.curricularUnits ?? []).map((unit) => unit.idUnit),
});

/** Curricular unit: { id, name, code, ects }. */
const curricularUnitFromApi = (unit) => ({
    id: unit.idUnit,
    name: unit.nameUnit,
    code: unit.codeUnit,
    ects: unit.ects,
});

/** Student: { id, number, name, email, birthday, enrollmentYear, courseId, gradeAverage, active }. */
const studentFromApi = (student) => ({
    id: student.idStudent,
    number: student.numberStudent,
    name: student.nameStudent,
    email: student.emailStudent,
    birthday: student.birthday ?? "",
    enrollmentYear: student.enrollmentYear,
    courseId: student.course?.idCourse ?? null,
    gradeAverage: student.gradeAverage ?? null,
    active: student.active ?? true,
});

/** Student as expected by the backend, from the form data of StudentFormPage. */
const studentToApi = (student) => ({
    numberStudent: student.number,
    nameStudent: student.name,
    emailStudent: student.email,
    birthday: student.birthday || null,
    enrollmentYear: Number(student.enrollmentYear),
    course: student.courseId ? { idCourse: student.courseId } : null,
    ...(student.password ? { password: student.password } : {}),
});

/** Administrator: { id, name, email }. The API never sends the password. */
const adminFromApi = (admin) => ({
    id: admin.idAdmin,
    name: admin.nameAdmin,
    email: admin.emailAdmin,
});

/** Teacher: { id, name, email, unitIds, active }. */
const teacherFromApi = (teacher) => ({
    id: teacher.idTeacher,
    name: teacher.nameTeacher,
    email: teacher.emailTeacher,
    unitIds: (teacher.curricularUnits ?? []).map((unit) => unit.idUnit),
    active: teacher.active ?? true,
});

const teacherToApi = (teacher) => ({
    nameTeacher: teacher.name,
    emailTeacher: teacher.email,
    ...(teacher.unitIds ? { unitIds: teacher.unitIds } : {}),
    ...(teacher.password ? { password: teacher.password } : {}),
});

/** Enrollment of a student in a unit in an academic year: { id, studentId, unitId, academicYear, grade, student }. */
const enrollmentFromApi = (enrollment) => ({
    id: enrollment.idEnrollment,
    studentId: enrollment.student?.idStudent,
    unitId: enrollment.curricularUnit?.idUnit,
    academicYear: enrollment.academicYear,
    grade: enrollment.cuGrade ?? null,
    student: enrollment.student ? studentFromApi(enrollment.student) : null,
});

/**
 * Enrollment as sent by the endpoints of a unit (list of the unit and grading): the student only has name and number.
 * Same shape as enrollmentFromApi, so the pages do not change.
 */
const unitEnrollmentFromApi = (enrollment) => ({
    id: enrollment.idEnrollment,
    studentId: enrollment.idStudent,
    unitId: enrollment.idUnit,
    academicYear: enrollment.academicYear,
    grade: enrollment.cuGrade ?? null,
    student: { id: enrollment.idStudent, number: enrollment.numberStudent, name: enrollment.nameStudent },
});

/** Sends a request to the backend and returns the JSON body, throwing an Error with the server message on failure. */
async function sendRequest(path, options) {
    const response = await fetchApi(path, {
        headers: { "Content-Type": "application/json" },
        ...options,
    });

    if (!response.ok) {
        let errorMessage = `Erro ${response.status} ao contactar o servidor`;
        let lineErrors;
        try {
            const body = await response.json();
            errorMessage = body.message || body.error || errorMessage;
            lineErrors = body.errors; // only the import endpoint sends it: [{ line, message }]
        } catch {
            // the error response had no JSON body; keep the generic message
        }
        const error = new Error(errorMessage);
        if (lineErrors) error.lineErrors = lineErrors;
        throw error;
    }
    return response.status === 204 ? null : response.json();
}

// ---------- Courses ----------

/** Returns every course. */
export async function getAllCourses() {
    const courses = await sendRequest("/courses");
    return courses.map(courseFromApi);
}

/** Returns the course with the given id. */
export async function getCourseById(id) {
    return courseFromApi(await sendRequest(`/courses/${id}`));
}

/**
 * Creates a course from { name, code } (with its units, when `unitIds` is given) in a single request,
 * so the course is never created without the chosen units. Returns the created course.
 */
export async function createCourse(course) {
    const createdCourse = await sendRequest("/courses", {
        method: "POST",
        body: JSON.stringify({
            codeCourse: course.code,
            nameCourse: course.name,
            ...(course.unitIds ? { unitIds: course.unitIds } : {}),
        }),
    });
    return courseFromApi(createdCourse);
}

/**
 * Saves the name and code of a course (and its units, when `unitIds` is given) in a single request,
 * so the course is never left only partly changed. Returns the updated course.
 */
export async function updateCourse(id, course) {
    const updatedCourse = await sendRequest(`/courses/${id}`, {
        method: "PUT",
        body: JSON.stringify({
            codeCourse: course.code,
            nameCourse: course.name,
            ...(course.unitIds ? { unitIds: course.unitIds } : {}),
        }),
    });
    return courseFromApi(updatedCourse);
}

/** Replaces the curricular units associated with a course and returns the updated course. */
export async function setCourseUnits(id, unitIds) {
    const updatedCourse = await sendRequest(`/courses/${id}/units`, {
        method: "PUT",
        body: JSON.stringify(unitIds),
    });
    return courseFromApi(updatedCourse);
}

// ---------- Curricular units ----------

/** Returns every curricular unit. */
export async function getAllCurricularUnits() {
    const units = await sendRequest("/units");
    return units.map(curricularUnitFromApi);
}

/** Creates a curricular unit from { name, code, ects } and returns it. */
export async function createCurricularUnit(unit) {
    const createdUnit = await sendRequest("/units", {
        method: "POST",
        body: JSON.stringify({ codeUnit: unit.code, nameUnit: unit.name, ects: unit.ects }),
    });
    return curricularUnitFromApi(createdUnit);
}

/** Saves the name, code and ECTS of a curricular unit and returns the updated unit. */
export async function updateCurricularUnit(id, unit) {
    const updatedUnit = await sendRequest(`/units/${id}`, {
        method: "PUT",
        body: JSON.stringify({ codeUnit: unit.code, nameUnit: unit.name, ects: unit.ects }),
    });
    return curricularUnitFromApi(updatedUnit);
}

// ---------- Students ----------

/** Returns every student. */
export async function getAllStudents() {
    const students = await sendRequest("/students");
    return students.map(studentFromApi);
}

/** Creates a student from the form data and returns it. */
export async function createStudent(student) {
    const createdStudent = await sendRequest("/students", {
        method: "POST",
        body: JSON.stringify(studentToApi(student)),
    });
    return studentFromApi(createdStudent);
}

/**
 * Creates all the students of the list in one request (all or nothing) and returns how many were created.
 * When a line is invalid the error has `lineErrors`: [{ line, message }] and nothing was created.
 */
export async function importStudents(students, password) {
    const result = await sendRequest("/students/import", {
        method: "POST",
        body: JSON.stringify({
            password,
            students: students.map((student) => ({ line: student.line, student: studentToApi(student) })),
        }),
    });
    return result.created;
}

/** Saves the data of a student and returns the updated student. */
export async function updateStudent(id, student) {
    const updatedStudent = await sendRequest(`/students/${id}`, {
        method: "PUT",
        body: JSON.stringify(studentToApi(student)),
    });
    return studentFromApi(updatedStudent);
}

/** Deactivates a student: they can no longer log in, and an open session ends on its next request. */
export async function deactivateStudent(id) {
    return studentFromApi(await sendRequest(`/students/${id}/deactivate`, { method: "PATCH" }));
}

/** Activates a student again, so they can log in again. */
export async function activateStudent(id) {
    return studentFromApi(await sendRequest(`/students/${id}/activate`, { method: "PATCH" }));
}

// ---------- Administrators ----------

/** Returns every administrator. */
export async function getAllAdmins() {
    const admins = await sendRequest("/admin");
    return admins.map(adminFromApi);
}

/**
 * Creates an administrator from the form data ({ name, email, password }). The server refuses a short password
 * (400) and an e-mail already used by any account (409), with the message in Portuguese. Returns the new admin.
 */
export async function createAdmin(admin) {
    const createdAdmin = await sendRequest("/admin", {
        method: "POST",
        body: JSON.stringify({ nameAdmin: admin.name, emailAdmin: admin.email, passwordAdmin: admin.password }),
    });
    return adminFromApi(createdAdmin);
}

/**
 * Saves the name, the e-mail and, when `password` is filled in, the password of an administrator. Without a password
 * the current one is kept. Same errors as creating (400 / 409), plus 404 if the admin no longer exists.
 */
export async function updateAdmin(id, admin) {
    const updatedAdmin = await sendRequest(`/admin/${id}`, {
        method: "PUT",
        body: JSON.stringify({
            nameAdmin: admin.name,
            emailAdmin: admin.email,
            ...(admin.password ? { passwordAdmin: admin.password } : {}),
        }),
    });
    return adminFromApi(updatedAdmin);
}

/**
 * Deletes an administrator, who can no longer log in. The server refuses (409) the logged-in admin's own account
 * and the last administrator.
 */
export async function deleteAdmin(id) {
    await sendRequest(`/admin/${id}`, { method: "DELETE" });
}

// ---------- Teachers ----------

/** Returns every teacher. */
export async function getAllTeachers() {
    const teachers = await sendRequest("/teachers");
    return teachers.map(teacherFromApi);
}

/** Returns the teacher with the given id. */
export async function getTeacherById(id) {
    return teacherFromApi(await sendRequest(`/teachers/${id}`));
}

/**
 * Creates a teacher from the form data (with the units they teach, when `unitIds` is given) in a single request,
 * so the teacher is never created without the chosen units. Returns the created teacher.
 */
export async function createTeacher(teacher) {
    const createdTeacher = await sendRequest("/teachers", {
        method: "POST",
        body: JSON.stringify(teacherToApi(teacher)),
    });
    return teacherFromApi(createdTeacher);
}

/**
 * Saves the data of a teacher (and the units they teach, when `unitIds` is given) in a single request,
 * so the teacher is never left only partly changed. Returns the updated teacher.
 */
export async function updateTeacher(id, teacher) {
    const updatedTeacher = await sendRequest(`/teachers/${id}`, {
        method: "PUT",
        body: JSON.stringify(teacherToApi(teacher)),
    });
    return teacherFromApi(updatedTeacher);
}

/** Deactivates a teacher: they can no longer log in, and an open session ends on its next request. */
export async function deactivateTeacher(id) {
    return teacherFromApi(await sendRequest(`/teachers/${id}/deactivate`, { method: "PATCH" }));
}

/** Activates a teacher again, so they can log in again. */
export async function activateTeacher(id) {
    return teacherFromApi(await sendRequest(`/teachers/${id}/activate`, { method: "PATCH" }));
}

/** Returns the curricular units taught by a teacher. */
export async function getTeacherUnits(id) {
    const units = await sendRequest(`/teachers/${id}/units`);
    return units.map(curricularUnitFromApi);
}

/** Replaces the curricular units taught by a teacher and returns the updated teacher. */
export async function setTeacherUnits(id, unitIds) {
    const updatedTeacher = await sendRequest(`/teachers/${id}/units`, {
        method: "PUT",
        body: JSON.stringify(unitIds),
    });
    return teacherFromApi(updatedTeacher);
}

// ---------- Enrollments and grades ----------

/** Returns every enrollment of every student. */
export async function getAllEnrollments() {
    const enrollments = await sendRequest("/enrollments");
    return enrollments.map(enrollmentFromApi);
}

/** Returns the enrollments (with the students) of a curricular unit. */
export async function getEnrollmentsOfUnit(unitId) {
    const enrollments = await sendRequest(`/units/${unitId}/enrollments`);
    return enrollments.map(unitEnrollmentFromApi);
}

/** Enrolls a student in a curricular unit and returns the new enrollment. */
export async function createEnrollment(studentId, unitId) {
    const enrollment = await sendRequest("/enrollments", {
        method: "POST",
        body: JSON.stringify({ studentId, unitId }),
    });
    return enrollmentFromApi(enrollment);
}

/**
 * Registers the grades of a CSV file in a unit, for the enrollments of the current academic year, and returns how
 * many were registered. All or nothing: on 400 the error has `lineErrors` ([{ line, message }]) and no grade changed.
 */
export async function importGrades(unitId, grades) {
    const result = await sendRequest(`/units/${unitId}/grades/import`, {
        method: "POST",
        body: JSON.stringify({
            grades: grades.map(({ line, numberStudent, grade }) => ({ line, numberStudent, grade })),
        }),
    });
    return result.imported;
}

/** Registers or changes the grade (0-20) of an enrollment; null clears it. */
export async function setEnrollmentGrade(enrollmentId, grade) {
    const enrollment = await sendRequest(`/enrollments/${enrollmentId}/grade`, {
        method: "PUT",
        body: JSON.stringify({ grade }),
    });
    return unitEnrollmentFromApi(enrollment);
}

/**
 * "Minhas UCs": the units the logged-in student is enrolled in with their grades, as
 * { gradeAverage, units: [{ idUnit, codeUnit, nameUnit, ects, grade, academicYear }] }: a unit taken in more than one
 * academic year comes once, with the best grade and its year. A student can only ask for their own number.
 */
export async function getStudentGrades(studentNumber) {
    return sendRequest(`/students/${encodeURIComponent(studentNumber)}/grades`);
}

/** Removes an enrollment (and its grade). */
export async function unenrollStudent(enrollmentId) {
    await sendRequest(`/enrollments/${enrollmentId}`, { method: "DELETE" });
}


// ---------- Group configuration ----------
/** Modes of a group configuration, as the backend names them (GroupFormationMode). */
export const GROUP_MODES = { ROLES: "ROLES", COLD_START: "COLD_START" };

// ---------- Group assignments (trabalhos) ----------
/** States of a group assignment; one of a past academic year always comes as ARCHIVED. */
export const ASSIGNMENT_STATUS = { OPEN: "OPEN", GROUPS_FORMED: "GROUPS_FORMED", ARCHIVED: "ARCHIVED" };

/**
 * Teacher / administrator: the assignments of a curricular unit, newest academic year first. Each one is
 * { idAssignment, idUnit, codeUnit, nameUnit, academicYear, name, status, createdAt, createdBy, mode, groupSize,
 * numberOfGroups }. Without `includeArchived` only the open assignments of the current year come.
 */
export async function getUnitAssignments(unitId, includeArchived = false) {
    const query = includeArchived ? "?includeArchived=true" : "";
    return sendRequest(`/units/${unitId}/assignments${query}`);
}

/** Teacher of the unit: creates an assignment in the current academic year and returns it. */
export async function createAssignment(unitId, name) {
    return sendRequest(`/units/${unitId}/assignments`, {
        method: "POST",
        body: JSON.stringify({ name }),
    });
}

/** Teacher of the unit: gives the assignment a new name and returns it. */
export async function renameAssignment(assignmentId, name) {
    return sendRequest(`/assignments/${assignmentId}`, {
        method: "PATCH",
        body: JSON.stringify({ name }),
    });
}

/** Teacher of the unit: archives the assignment (from then on it can only be consulted) and returns it. */
export async function archiveAssignment(assignmentId) {
    return sendRequest(`/assignments/${assignmentId}`, {
        method: "PATCH",
        body: JSON.stringify({ status: ASSIGNMENT_STATUS.ARCHIVED }),
    });
}

/** Keeps only what the pages use of a configuration; mode is ROLES for configurations made before cold start. */
function toConfiguration(configuration) {
    return {
        mode: configuration.mode ?? GROUP_MODES.ROLES,
        numberOfStudents: configuration.numberOfStudents,
        roles: configuration.roles ?? [],
    };
}

/** Returns { mode, numberOfStudents, roles } of a group assignment, or null if it has no configuration yet. */
export async function getGroupConfiguration(assignmentId) {
    const response = await fetchApi(`/assignments/${assignmentId}/group-configuration`);
    if (response.status === 404) {
        return null;
    }
    if (!response.ok) {
        throw new Error(`Erro ${response.status} ao carregar a configuração de grupos`);
    }
    return toConfiguration(await response.json());
}

/**
 * Creates the group configuration of a group assignment and returns it. Once created it is final.
 * In cold start mode only the number of students is sent, without roles.
 */
export async function createGroupConfiguration(assignmentId, configuration) {
    const isColdStart = configuration.mode === GROUP_MODES.COLD_START;
    const savedConfiguration = await sendRequest(`/assignments/${assignmentId}/group-configuration`, {
        method: "POST",
        body: JSON.stringify({
            numberOfStudents: configuration.numberOfStudents,
            mode: configuration.mode ?? GROUP_MODES.ROLES,
            ...(isColdStart ? {} : { roles: configuration.roles }),
        }),
    });
    return toConfiguration(savedConfiguration);
}

/**
 * Teacher / administrator: the groups of a cold start assignment formed from the quiz profiles, without saving them, as
 * { numberOfGroups, studentsWithoutQuiz, groups: [{ groupNumber, members }] }. The role of each member is their
 * profile (a QUIZ_ROLES key), or null if they did not answer the quiz.
 */
export async function getColdStartDistribution(assignmentId) {
    return sendRequest(`/assignments/${assignmentId}/cold-start-distribution`);
}

/**
 * Teacher / administrator: how many students already submitted their role preferences for the configuration of
 * an assignment (0 in cold start mode). Shown before deleting the configuration.
 */
export async function getPreferenceCount(assignmentId) {
    const { count } = await sendRequest(`/assignments/${assignmentId}/group-configuration/preference-count`);
    return count;
}

/**
 * Teacher of the unit / administrator: deletes the group configuration of an assignment, every student answer and
 * the saved groups. The students of the unit are notified.
 */
export async function deleteGroupConfiguration(assignmentId) {
    await sendRequest(`/assignments/${assignmentId}/group-configuration`, { method: "DELETE" });
}

// ---------- Students of a curricular unit ----------
/** Returns the student numbers associated with a curricular unit. */
export async function getUnitStudents(unitId) {
    return sendRequest(`/units/${unitId}/students`);
}

/** Associates a student with a curricular unit and returns the saved student number. */
export async function enrollStudent(unitId, studentNumber) {
    const saved = await sendRequest(`/units/${unitId}/students`, {
        method: "POST",
        body: JSON.stringify({ studentNumber }),
    });
    return saved.studentNumber;
}

/**
 * Removes a student from a curricular unit. Nothing is deleted: the enrollment becomes inactive and the student
 * disappears from the platform until the administrator reactivates them.
 */
export async function removeStudent(unitId, studentNumber) {
    await sendRequest(`/units/${unitId}/students/${encodeURIComponent(studentNumber)}`, { method: "DELETE" });
}

/** Administrator: returns the student numbers removed from a curricular unit (inactive enrollments). */
export async function getInactiveUnitStudents(unitId) {
    return sendRequest(`/units/${unitId}/students/inactive`);
}

/**
 * Administrator: reactivates a student removed from a curricular unit. They get back their role preference and,
 * if the groups saved then still exist, their place in the same group. Returns the student number.
 */
export async function reactivateStudent(unitId, studentNumber) {
    const saved = await sendRequest(`/units/${unitId}/students/${encodeURIComponent(studentNumber)}/reactivate`, {
        method: "POST",
    });
    return saved.studentNumber;
}

// ---------- Student area ----------
/**
 * Returns the group assignments of the student this academic year that already have a configuration and are not
 * archived, sorted by unit code. With `mode` (e.g. GROUP_MODES.ROLES) only the assignments configured in that mode:
 * the role preferences page leaves out the cold start ones, which have no roles.
 */
export async function getStudentAssignments(studentNumber, mode) {
    const query = mode ? `?mode=${encodeURIComponent(mode)}` : "";
    return sendRequest(`/students/${encodeURIComponent(studentNumber)}/assignments${query}`);
}

/** Returns the notifications of the student, newest first. */
export async function getNotifications(studentNumber) {
    return sendRequest(`/students/${encodeURIComponent(studentNumber)}/notifications`);
}

/** Marks a notification of the student as read and returns it. */
export async function markNotificationAsRead(studentNumber, notificationId) {
    return sendRequest(`/students/${encodeURIComponent(studentNumber)}/notifications/${notificationId}/read`, {
        method: "PATCH",
    });
}

// ---------- Role preferences ----------
/** Returns the roles a student can rank in a group assignment. */
export async function getAvailableRoles(assignmentId) {
    return sendRequest(`/assignments/${assignmentId}/roles`);
}

/** Returns the roles a student already ranked in the assignment, or null if they have not submitted yet. */
export async function getRolePreference(assignmentId, studentNumber) {
    const response = await fetchApi(`/assignments/${assignmentId}/role-preferences/${encodeURIComponent(studentNumber)}`);
    if (response.status === 404) {
        return null;
    }
    if (!response.ok) {
        let errorMessage = `Erro ${response.status} ao carregar as preferências`;
        try {
            errorMessage = (await response.json()).error || errorMessage;
        } catch {
            // no JSON body; keep the generic message
        }
        throw new Error(errorMessage);
    }
    return (await response.json()).rankedRoles;
}

/** Submits or updates the ranking of roles of a student and returns the saved ranking. */
export async function submitRolePreference(assignmentId, studentNumber, rankedRoles) {
    const saved = await sendRequest(`/assignments/${assignmentId}/role-preferences/${encodeURIComponent(studentNumber)}`, {
        method: "PUT",
        body: JSON.stringify({ rankedRoles }),
    });
    return saved.rankedRoles;
}

// ---------- Cold-start quiz ----------
/**
 * Returns the initial profile of the student, { numberStudent, scores, dominantRoles, answeredQuestions, completedAt },
 * or null if they have not answered the quiz yet (the backend answers 204). Throws if the student does not exist.
 */
export async function getQuizResult(studentNumber) {
    return sendRequest(`/students/${encodeURIComponent(studentNumber)}/quiz`);
}

/** Saves the answers of the student (the profile chosen in each question, in order) and returns the initial profile. */
export async function submitQuiz(studentNumber, answers) {
    return sendRequest(`/students/${encodeURIComponent(studentNumber)}/quiz`, {
        method: "PUT",
        body: JSON.stringify({ answers }),
    });
}

// ---------- Saved groups ----------
/**
 * Teacher / administrator: the saved groups of an assignment, as { savedAt, groups: [{ groupNumber, gradeAverage, members }] }.
 * Each member has { studentNumber, nameStudent, gradeAverage, role, preferenceRank }; role is null for a student
 * left over, who has no role. `groups` is empty if the groups were not saved yet.
 */
export async function getSavedGroups(assignmentId) {
    return sendRequest(`/assignments/${assignmentId}/groups`);
}

/** Teacher: forms the groups with the current data and saves them as the final result. Returns them. */
export async function saveGroups(assignmentId) {
    return sendRequest(`/assignments/${assignmentId}/groups`, { method: "POST" });
}

/** Teacher of the unit / administrator: deletes the saved groups of an assignment, so they can be formed again. */
export async function deleteSavedGroups(assignmentId) {
    await sendRequest(`/assignments/${assignmentId}/groups`, { method: "DELETE" });
}

/**
 * Student: their group in an assignment, as { groupNumber, members: [{ studentNumber, nameStudent }] }.
 * The response never has roles. Throws with the server message when the groups were not formed yet.
 */
export async function getStudentGroup(assignmentId, studentNumber) {
    return sendRequest(`/assignments/${assignmentId}/groups/students/${encodeURIComponent(studentNumber)}`);
}
