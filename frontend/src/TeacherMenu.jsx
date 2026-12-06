import { useCallback, useEffect, useState } from "react";
import { getTeacherUnits } from "./api";
import Toast from "./components/Toast";
import UserLayout, { ShortcutCard } from "./components/UserLayout";
import { BookIcon, GridIcon, GroupsIcon, InfoIcon, UsersIcon } from "./components/Icons";
import { Card, ErrorBanner, Notice, PageHeader } from "./components/ui";
import GroupConfigurationPage from "./pages/GroupConfigurationPage";
import SavedGroupsPage from "./pages/SavedGroupsPage";
import TeacherGradesPage from "./pages/TeacherGradesPage";

const SECTIONS = [
    { section: "home", label: "Início", icon: GridIcon },
    { section: "students", label: "Alunos e notas", icon: UsersIcon },
    { section: "groups", label: "Configuração de grupos", icon: GroupsIcon },
    { section: "savedGroups", label: "Grupos formados", icon: BookIcon },
];

export default function TeacherMenu({ user, onLogout }) {
    const [section, setSection] = useState("home");
    const [units, setUnits] = useState([]);
    const [isLoading, setIsLoading] = useState(true);
    const [loadError, setLoadError] = useState("");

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
    } else if (section === "groups") {
        page = <GroupConfigurationPage units={units} onNotify={showToast} />;
    } else if (section === "savedGroups") {
        page = <SavedGroupsPage units={units} onNotify={showToast} />;
    } else {
        page = (
            <div className="mx-auto max-w-[1180px]">
                <PageHeader title={`Olá, ${firstName}`} description="Configure e consulte os grupos das UCs que leciona." />

                <div className="mt-6 grid gap-4 md:grid-cols-2">
                    <ShortcutCard icon={GroupsIcon} title="Configuração de grupos"
                        description="Defina quantos alunos tem cada grupo e se são formados por roles ou pelo quiz inicial."
                        onClick={() => setSection("groups")} />
                    <ShortcutCard icon={BookIcon} title="Grupos formados"
                        description="Forme e guarde os grupos de uma UC e consulte os alunos e a role ou o perfil do quiz de cada um."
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