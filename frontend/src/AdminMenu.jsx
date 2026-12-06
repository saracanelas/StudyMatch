import { useCallback, useEffect, useState } from "react";
import { activateStudent, activateTeacher, createEnrollment, deactivateStudent, deactivateTeacher, deleteAdmin, getAllAdmins, getAllCourses, getAllCurricularUnits, getAllEnrollments, getAllStudents, getAllTeachers, unenrollStudent } from "./api";
import AdminLayout from "./components/AdminLayout";
import { nameFromEmail } from "./components/format";
import Toast from "./components/Toast";
import AdminFormPage from "./pages/AdminFormPage";
import AdminOverviewPage from "./pages/AdminOverviewPage";
import AdminsPage from "./pages/AdminsPage";
import AssignmentsPage from "./pages/AssignmentsPage";
import CatalogPage from "./pages/CatalogPage";
import CourseFormPage from "./pages/CourseFormPage";
import GroupConfigurationPage from "./pages/GroupConfigurationPage";
import SavedGroupsPage from "./pages/SavedGroupsPage";
import UnitStudentsPage from "./pages/UnitStudentsPage";
import StudentFormPage from "./pages/StudentFormPage";
import StudentsPage from "./pages/StudentsPage";
import TeacherFormPage from "./pages/TeacherFormPage";
import TeachersPage from "./pages/TeachersPage";
import UnitFormPage from "./pages/UnitFormPage";
import StudentImportPage from "./pages/StudentImportPage";


/**
 * Administrator area. Loads the catalogue (courses, units), the students and their enrollments,
 * shows the overview pages inside the sidebar layout and opens the create / edit forms as full pages.
 * `adminId` is the logged-in admin; `onOwnDataChange` receives their new data when they edit themselves.
 */
export default function AdminMenu({ adminId, adminEmail, onLogout, onOwnDataChange }) {
    // Open page in the sidebar: "overview" (Visão geral, the home page), "catalog" (Cursos e UCs), "students",
    // "teachers", "unitStudents", "assignments", "groups", "savedGroups" or "admins"
    const [section, setSection] = useState("overview");
    // The assignment last opened from "Trabalhos", as { unitId, assignmentId }: the group pages open with it chosen
    const [assignmentSelection, setAssignmentSelection] = useState(null);
    // Open form: null, or { type: "course" | "unit" | "student" | "teacher" | "admin", id } (id is null when creating)
    const [form, setForm] = useState(null);

    const [data, setData] = useState({ courses: [], units: [], students: [], teachers: [], enrollments: [], admins: [] });
    const [isLoading, setIsLoading] = useState(true);
    const [loadError, setLoadError] = useState("");
    const [lastUpdated, setLastUpdated] = useState(null);
    // Changes after every enrollment change, so that the open UC panel reloads its students
    const [refreshKey, setRefreshKey] = useState(0);

    const [catalogTab, setCatalogTab] = useState("courses");
    const [selectedCourseId, setSelectedCourseId] = useState(null);
    const [selectedUnitId, setSelectedUnitId] = useState(null);
    const [studentsTab, setStudentsTab] = useState("students");
    const [selectedStudentId, setSelectedStudentId] = useState(null);
    const [selectedGradesUnitId, setSelectedGradesUnitId] = useState(null);

    const [toast, setToast] = useState(null);
    const showToast = useCallback((type, text) => setToast({ type, text, id: Date.now() }), []);
    const closeToast = useCallback(() => setToast(null), []);

    /** Reads everything from the backend again. */
    const reload = useCallback(
        () =>
            Promise.all([getAllCourses(), getAllCurricularUnits(), getAllStudents(), getAllTeachers(), getAllEnrollments(), getAllAdmins()])
                .then(([courses, units, students, teachers, enrollments, admins]) => {
                    setData({ courses, units, students, teachers, enrollments, admins });
                    setLoadError("");
                    setLastUpdated(new Date());
                })
                .catch((error) => setLoadError(`Não foi possível carregar os dados: ${error.message}`))
                .finally(() => setIsLoading(false)),
        []
    );

    useEffect(() => {
        reload();
    }, [reload]);

    /** Closes the form, shows a success message and reloads the data. */
    async function afterSave(message) {
        setForm(null);
        showToast("success", message);
        await reload();
    }

    // ---------- Enrollments and grades ----------

    /** Runs an enrollment change, then reloads; returns true on success. */
    async function changeEnrollments(action, successMessage) {
        try {
            await action();
            showToast("success", successMessage);
            await reload();
            setRefreshKey((key) => key + 1);
            return true;
        } catch (error) {
            showToast("error", error.message);
            return false;
        }
    }

    const handleEnroll = (studentId, unitId) =>
        changeEnrollments(() => createEnrollment(studentId, unitId), "Inscrição registada.");

    const handleUnenroll = (enrollment) =>
        changeEnrollments(() => unenrollStudent(enrollment.id), "Inscrição anulada.");

    // ---------- Teachers: activate / deactivate ----------

    /**
     * Asks for confirmation (saying which units the teacher loses), deactivates the teacher and confirms it
     * afterwards. The units are removed from the teacher and must be associated with another one.
     */
    async function handleDeactivateTeacher(teacher) {
        const unitCodes = teacher.unitIds
            .map((id) => data.units.find((unit) => unit.id === id)?.code)
            .filter(Boolean)
            .join(", ");
        const unitsWarning = unitCodes
            ? `As UCs ${unitCodes} deixam de lhe estar atribuídas e terão de ser associadas a outro docente. `
            : "";
        const confirmed = window.confirm(
            `Tem a certeza que pretende desativar o docente ${teacher.name}?\n\n` +
                "Deixa de conseguir iniciar sessão e, se tiver uma sessão aberta, perde o acesso. " +
                unitsWarning +
                "Pode voltar a ativá-lo mais tarde, mas fica sem UCs."
        );
        if (!confirmed) return;
        try {
            await deactivateTeacher(teacher.id);
            showToast(
                "success",
                unitCodes
                    ? `Docente ${teacher.name} desativado. Já não consegue aceder ao sistema; associe as UCs ${unitCodes} a outro docente.`
                    : `Docente ${teacher.name} desativado. Já não consegue aceder ao sistema.`
            );
            await reload();
        } catch (error) {
            showToast("error", error.message);
        }
    }

    /** Asks for confirmation and activates the teacher again, who comes back with no units. */
    async function handleActivateTeacher(teacher) {
        const confirmed = window.confirm(
            `Ativar o docente ${teacher.name}? Volta a conseguir iniciar sessão, mas sem UCs atribuídas. ` +
                "Pode atribuir-lhas depois em \"Editar\"."
        );
        if (!confirmed) return;
        try {
            await activateTeacher(teacher.id);
            showToast("success", `Docente ${teacher.name} ativado, sem UCs. Pode atribuir-lhas em "Editar".`);
            await reload();
        } catch (error) {
            showToast("error", error.message);
        }
    }

    // ---------- Students: activate / deactivate ----------

    /**
     * Asks for confirmation (saying which UCs the student leaves), deactivates the student and confirms it
     * afterwards. The student leaves their UCs and the saved groups; the UCs, grades and preferences are kept but
     * hidden until the student is activated again.
     */
    async function handleDeactivateStudent(student) {
        const unitCodes = data.enrollments
            .filter((enrollment) => enrollment.studentId === student.id)
            .map((enrollment) => data.units.find((unit) => unit.id === enrollment.unitId)?.code)
            .filter(Boolean)
            .join(", ");
        const leaves = unitCodes ? `Sai das UCs ${unitCodes} e dos grupos.` : "Sai das UCs e dos grupos.";
        const confirmed = window.confirm(
            `Tem a certeza que pretende desativar o estudante ${student.name} (nº ${student.number})?\n\n` +
                "Deixa de conseguir iniciar sessão e, se tiver uma sessão aberta, perde o acesso. " +
                `${leaves} As UCs, as notas e as preferências ficam guardadas mas deixam de estar visíveis, ` +
                "e voltam a aparecer quando o estudante for reativado."
        );
        if (!confirmed) return;
        try {
            await deactivateStudent(student.id);
            showToast(
                "success",
                `Estudante ${student.name} desativado. ${leaves} O histórico fica guardado e volta a aparecer quando for reativado.`
            );
            await reload();
        } catch (error) {
            showToast("error", error.message);
        }
    }

    /**
     * Asks for confirmation and activates the student again. Their UCs, grades and preferences are visible again;
     * to take part in the groups of a UC, the administrator reactivates them in that UC.
     */
    async function handleActivateStudent(student) {
        const confirmed = window.confirm(
            `Ativar o estudante ${student.name} (nº ${student.number})? Volta a conseguir iniciar sessão e as UCs, ` +
                "as notas e as preferências voltam a aparecer. Para voltar aos grupos de uma UC, " +
                "reative-o nessa UC em \"Alunos das UCs\"."
        );
        if (!confirmed) return;
        try {
            await activateStudent(student.id);
            showToast(
                "success",
                `Estudante ${student.name} ativado. Para voltar aos grupos de uma UC, reative-o em "Alunos das UCs".`
            );
            await reload();
        } catch (error) {
            showToast("error", error.message);
        }
    }

    // ---------- Administrators ----------

    /** Asks for confirmation and deletes an administrator; the server's message is shown if it refuses (409). */
    async function handleDeleteAdmin(admin) {
        if (!window.confirm(`Eliminar o administrador ${admin.name}? Esta pessoa deixa de ter acesso ao StudyMatch.`)) return;
        try {
            await deleteAdmin(admin.id);
            showToast("success", "Administrador eliminado.");
        } catch (error) {
            showToast("error", error.message);
        }
        // Reloads also after an error: the list may be out of date (e.g. another admin deleted someone meanwhile)
        await reload();
    }

    const handleLoadError = useCallback((error) => showToast("error", error.message), [showToast]);

    // ---------- Forms (full pages, without the sidebar) ----------

    const { courses, units, students, teachers, enrollments, admins } = data;
    let formPage = null;

    if (form?.type === "course") {
        formPage = (
            <CourseFormPage
                key={form.id ?? "new"}
                course={courses.find((course) => course.id === form.id)}
                units={units}
                onCancel={() => setForm(null)}
                onSaved={async ({ courseId }) => {
                    setCatalogTab("courses");
                    setSelectedCourseId(courseId);
                    await afterSave(form.id ? "Curso atualizado." : "Curso criado.");
                }}
            />
        );
    } else if (form?.type === "unit") {
        formPage = (
            <UnitFormPage
                key={form.id ?? "new"}
                unit={units.find((unit) => unit.id === form.id)}
                courses={courses}
                onCancel={() => setForm(null)}
                onSaved={async ({ unitId }) => {
                    if (catalogTab === "courses") setCatalogTab("units");
                    setSelectedUnitId(unitId);
                    await afterSave(form.id ? "UC atualizada." : "UC criada.");
                }}
            />
        );
    } else if (form?.type === "student") {
        formPage = (
            <StudentFormPage
                key={form.id ?? "new"}
                student={students.find((student) => student.id === form.id)}
                courses={courses}
                onCancel={() => setForm(null)}
                onSaved={async (saved, isEditing) => {
                    setStudentsTab("students");
                    setSelectedStudentId(saved.id);
                    await afterSave(isEditing ? "Estudante atualizado." : "Estudante criado.");
                }}
            />
        );
     } else if (form?.type === "studentImport") {
        formPage = (
            <StudentImportPage
                courses={courses}
                onCancel={() => setForm(null)}
                onFinished={async (created) => {
                    setStudentsTab("students");
                    await afterSave(created > 0 ? `${created} estudante(s) importado(s).` : "Importação terminada.");
                }}
            />
        );
    } else if (form?.type === "teacher") {
        formPage = (
            <TeacherFormPage
                key={form.id ?? "new"}
                teacher={teachers.find((teacher) => teacher.id === form.id)}
                units={units}
                onCancel={() => setForm(null)}
                onSaved={async (saved, isEditing) => {
                    await afterSave(isEditing ? "Docente atualizado." : "Docente criado.");
                }}
            />
        );
    } else if (form?.type === "admin") {
        formPage = (
            <AdminFormPage
                key={form.id ?? "new"}
                admin={admins.find((admin) => admin.id === form.id)}
                onCancel={() => setForm(null)}
                onSaved={async (saved, isEditing) => {
                    setSection("admins");
                    const isSelf = isEditing && String(saved.id) === String(adminId);
                    if (isSelf) onOwnDataChange(saved); // the panel shows the new name and e-mail at once
                    await afterSave(
                        isSelf
                            ? "Os seus dados foram atualizados."
                            : isEditing
                              ? "Administrador atualizado."
                              : "Administrador criado. Já pode iniciar sessão com o email e a palavra-passe definidos."
                    );
                }}
            />
        );
    }
    
    return (
        <>
            {formPage ?? (
                <AdminLayout
                    adminEmail={adminEmail}
                    onLogout={onLogout}
                    section={section}
                    onNavigate={setSection}
                    counts={{ students: students.length, teachers: teachers.length, admins: admins.length }}

                >
                    {section === "overview" ? (
                        <AdminOverviewPage
                            firstName={nameFromEmail(adminEmail).split(" ")[0]}
                            courses={courses}
                            units={units}
                            students={students}
                            teachers={teachers}
                            admins={admins}
                            isLoading={isLoading}
                            loadError={loadError}
                            onNavigate={setSection}
                        />
                    ) : section === "catalog" ? (
                        <CatalogPage
                            courses={courses}
                            units={units}
                            isLoading={isLoading}
                            loadError={loadError}
                            lastUpdated={lastUpdated}
                            tab={catalogTab}
                            onTabChange={setCatalogTab}
                            selectedCourseId={selectedCourseId}
                            onSelectCourse={setSelectedCourseId}
                            selectedUnitId={selectedUnitId}
                            onSelectUnit={setSelectedUnitId}
                            onNewCourse={() => setForm({ type: "course", id: null })}
                            onEditCourse={(id) => setForm({ type: "course", id })}
                            onNewUnit={() => setForm({ type: "unit", id: null })}
                            onEditUnit={(id) => setForm({ type: "unit", id })}
                        />
                    ) : section === "admins" ? (
                        <AdminsPage
                            admins={admins}
                            currentId={adminId}
                            isLoading={isLoading}
                            loadError={loadError}
                            onNewAdmin={() => setForm({ type: "admin", id: null })}
                            onEditAdmin={(id) => setForm({ type: "admin", id })}
                            onDeleteAdmin={handleDeleteAdmin}
                        />
                    ) : section === "teachers" ? (
                        <TeachersPage
                            teachers={teachers}
                            units={units}
                            isLoading={isLoading}
                            loadError={loadError}
                            lastUpdated={lastUpdated}
                            onNewTeacher={() => setForm({ type: "teacher", id: null })}
                            onEditTeacher={(id) => setForm({ type: "teacher", id })}
                            onDeactivateTeacher={handleDeactivateTeacher}
                            onActivateTeacher={handleActivateTeacher}
                        />
                    ) : section === "unitStudents" ? (
                        <UnitStudentsPage units={units} students={students} onNotify={showToast} />
                    ) : section === "assignments" ? (
                        <AssignmentsPage
                            units={units}
                            onNotify={showToast}
                            isAdmin
                            initialUnitId={assignmentSelection?.unitId}
                            onOpen={(assignment, target) => {
                                setAssignmentSelection({ unitId: assignment.idUnit, assignmentId: assignment.idAssignment });
                                setSection(target);
                            }}
                        />
                    ) : section === "groups" ? (
                        <GroupConfigurationPage units={units} onNotify={showToast} isAdmin initialSelection={assignmentSelection} />
                    ) : section === "savedGroups" ? (
                        <SavedGroupsPage units={units} onNotify={showToast} isAdmin initialSelection={assignmentSelection} />
                    ) : (
                        <StudentsPage
                            students={students}
                            courses={courses}
                            units={units}
                            enrollments={enrollments}
                            isLoading={isLoading}
                            loadError={loadError}
                            lastUpdated={lastUpdated}
                            refreshKey={refreshKey}
                            tab={studentsTab}
                            onTabChange={setStudentsTab}
                            selectedStudentId={selectedStudentId}
                            onSelectStudent={setSelectedStudentId}
                            selectedUnitId={selectedGradesUnitId}
                            onSelectUnit={setSelectedGradesUnitId}
                            onNewStudent={() => setForm({ type: "student", id: null })}
                            onImportStudents={() => setForm({ type: "studentImport" })}
                            onEditStudent={(id) => setForm({ type: "student", id })}
                            onDeactivateStudent={handleDeactivateStudent}
                            onActivateStudent={handleActivateStudent}
                            onEnroll={handleEnroll}
                            onUnenroll={handleUnenroll}
                            onLoadError={handleLoadError}
                        />
                    )}
                </AdminLayout>
            )}
            <Toast key={toast?.id} toast={toast} onClose={closeToast} />
        </>
    );
}
