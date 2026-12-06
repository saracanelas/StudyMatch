import { useCallback, useEffect, useState } from "react";
import { getTeacherUnits } from "./api";
import Toast from "./components/Toast";
import UserLayout, { ShortcutCard } from "./components/UserLayout";
import { BookIcon, GridIcon, GroupsIcon, InfoIcon, NewFileIcon, UsersIcon } from "./components/Icons";
import { Card, ErrorBanner, Notice, PageHeader } from "./components/ui";
import AssignmentsPage from "./pages/AssignmentsPage";
import GroupConfigurationPage from "./pages/GroupConfigurationPage";
import SavedGroupsPage from "./pages/SavedGroupsPage";
import TeacherGradesPage from "./pages/TeacherGradesPage";

const SECTIONS = [
    { section: "home", label: "Início", icon: GridIcon },
    { section: "students", label: "Alunos e notas", icon: UsersIcon },
    { section: "assignments", label: "Trabalhos", icon: NewFileIcon },
    { section: "groups", label: "Configuração de grupos", icon: GroupsIcon },
    { section: "savedGroups", label: "Grupos formados", icon: BookIcon },
];

export default function TeacherMenu({ user, onLogout }) {
    const [section, setSection] = useState("home");
    const [units, setUnits] = useState([]);
    const [isLoading, setIsLoading] = useState(true);
    const [loadError, setLoadError] = useState("");
    // The assignment last opened from "Trabalhos", as { unitId, assignmentId }: the group pages open with it chosen
    const [selection, setSelection] = useState(null);

    const [toast, setToast] = useState(null);
    const showToast = useCallback((type, text) => setToast({ type, text, id: Date.now() }), []);
    const closeToast = useCallback(() => setToast(null), []);

    useEffect(() => {
        let cancelled = false;
        getTeacherUnits(user.id)
            .then((teacherUnits) => { if (!cancelled) setUnits(teacherUnits); })
            .catch((error) => { if (!cancelled) setLoadError(`Não foi possível carregar as suas UCs: ${error.message}`); })
            .finally(() => { if (!cancelled) setIsLoading(false); });
        return () => { cancelled = true; };
    }, [user.id]);

    const firstName = (user.name ?? "").trim().split(/\s+/)[0] || "docente";

    /** Opens the configuration ("groups") or the groups ("savedGroups") of an assignment of the "Trabalhos" page. */
    function openAssignment(assignment, target) {
        setSelection({ unitId: assignment.idUnit, assignmentId: assignment.idAssignment });
        setSection(target);
    }
    const hasNoUnits = !isLoading && !loadError && units.length === 0;

    let page;
    if (section !== "home" && (isLoading || loadError)) {
        page = (
            <div className="mx-auto max-w-[880px]">
                {isLoading ? <p className="py-12 text-center text-sm text-muted">A carregar as suas UCs…</p> : <ErrorBanner message={loadError} />}
            </div>
        );
    } else if (section === "students") {
        page = <TeacherGradesPage units={units} onNotify={showToast} />;
    } else if (section === "assignments") {
        page = <AssignmentsPage units={units} onNotify={showToast} onOpen={openAssignment} initialUnitId={selection?.unitId} />;
    } else if (section === "groups") {
        page = <GroupConfigurationPage units={units} onNotify={showToast} initialSelection={selection} />;
    } else if (section === "savedGroups") {
        page = <SavedGroupsPage units={units} onNotify={showToast} initialSelection={selection} />;
    } else {
        page = (
            <div className="mx-auto max-w-[1180px]">
                <PageHeader title={`Olá, ${firstName}`} description="Crie os trabalhos das UCs que leciona e configure e consulte os seus grupos." />

                <div className="mt-6 grid gap-4 md:grid-cols-3">
                    <ShortcutCard icon={NewFileIcon} title="Trabalhos"
                        description="Crie os trabalhos de grupo de cada UC no ano letivo atual, arquive-os e consulte os de anos anteriores."
                        onClick={() => setSection("assignments")} />
                    <ShortcutCard icon={GroupsIcon} title="Configuração de grupos"
                        description="Defina, para cada trabalho, quantos alunos tem cada grupo e se são formados por roles ou pelo quiz inicial."
                        onClick={() => setSection("groups")} />
                    <ShortcutCard icon={BookIcon} title="Grupos formados"
                        description="Forme e guarde os grupos de um trabalho e consulte os alunos e a role ou o perfil do quiz de cada um."
                        onClick={() => setSection("savedGroups")} />
                </div>

                <Card className="mt-6 space-y-4">
                    <h2 className="text-base font-semibold">As minhas UCs</h2>
                    <ErrorBanner message={loadError} />
                    {isLoading && <p className="text-sm text-muted">A carregar…</p>}
                    {hasNoUnits && (
                        <Notice icon={InfoIcon}>
                            Ainda não tem nenhuma UC associada. Peça à administração para associar as UCs que leciona.
                        </Notice>
                    )}
                    {units.length > 0 && (
                        <ul className="overflow-hidden rounded-lg border border-line">
                            {units.map((unit) => (
                                <li key={unit.id} className="flex items-center gap-3 border-b border-line px-4 py-3 text-sm last:border-b-0">
                                    <span className="rounded-md bg-brand-soft px-2 py-1 text-xs font-semibold text-brand">{unit.code}</span>
                                    <span className="flex-1 font-medium">{unit.name}</span>
                                    {unit.ects != null && <span className="text-xs text-muted">{unit.ects} ECTS</span>}
                                </li>
                            ))}
                        </ul>
                    )}
                </Card>
            </div>
        );
    }

    return (
        <>
            <UserLayout areaLabel="Área do docente" roleLabel="Docente" user={user}
                items={SECTIONS} section={section} onNavigate={setSection} onLogout={onLogout}>
                {page}
            </UserLayout>
            <Toast key={toast?.id} toast={toast} onClose={closeToast} />
        </>
    );
}