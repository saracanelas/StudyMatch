import { useCallback, useState } from "react";
import Toast from "./components/Toast";
import UserLayout, { ShortcutCard } from "./components/UserLayout";
import { BookIcon, GridIcon, SlidersIcon, UsersIcon } from "./components/Icons";
import { ErrorBanner, PageHeader } from "./components/ui";
import QuizPage from "./pages/QuizPage";
import RolePreferencePage from "./pages/RolePreferencePage";
import StudentGroupPage from "./pages/StudentGroupPage";
import MyUnitsPage from "./pages/MyUnitsPage";

const SECTIONS = [
    { section: "home", label: "Início", icon: GridIcon },
    { section: "myUnits", label: "Minhas UCs", icon: BookIcon },
    { section: "quiz", label: "Quiz inicial", icon: BookIcon },
    { section: "rolePreferences", label: "Preferências de roles", icon: SlidersIcon },
    { section: "studentGroup", label: "O meu grupo", icon: UsersIcon },
];

export default function StudentMenu({ user, onLogout }) {
    const [section, setSection] = useState("home");

    const [toast, setToast] = useState(null);
    const showToast = useCallback((type, text) => setToast({ type, text, id: Date.now() }), []);
    const closeToast = useCallback(() => setToast(null), []);

    const studentNumber = user.studentNumber;
    const firstName = (user.name ?? "").trim().split(/\s+/)[0] || "estudante";

    let page;
    if (!studentNumber) {
        page = (
            <div className="mx-auto max-w-[880px]">
                <ErrorBanner message="Não foi possível identificar o teu número de estudante. Termina a sessão e entra de novo." />
            </div>
        );
    } else if (section === "myUnits") {
        page = <MyUnitsPage studentNumber={studentNumber} />;
    } else if (section === "quiz") {
        page = <QuizPage studentNumber={studentNumber} onNotify={showToast} />;
    } else if (section === "rolePreferences") {
        page = <RolePreferencePage studentNumber={studentNumber} onNotify={showToast} />;
    } else if (section === "studentGroup") {
        page = <StudentGroupPage studentNumber={studentNumber} />;
    } else {
        page = (
            <div className="mx-auto max-w-[1180px]">
                <PageHeader
                    title={`Olá, ${firstName}`}
                    description={`Número de estudante ${studentNumber}. Escolhe o que queres fazer.`}
                />
                <div className="mt-6 grid gap-4 md:grid-cols-3">
                    <ShortcutCard icon={BookIcon} title="Quiz inicial"
                        description="Responde ao quiz para descobrir o teu perfil de trabalho em grupo."
                        onClick={() => setSection("quiz")} />
                    <ShortcutCard icon={SlidersIcon} title="Preferências de roles"
                        description="Ordena as roles de cada trabalho de grupo, da que mais queres para a que menos queres."
                        onClick={() => setSection("rolePreferences")} />
                    <ShortcutCard icon={UsersIcon} title="O meu grupo"
                        description="Vê o teu grupo e os teus colegas assim que os grupos forem formados."
                        onClick={() => setSection("studentGroup")} />
                </div>
            </div>
        );
    }

    return (
        <>
            <UserLayout areaLabel="Área do estudante" roleLabel="Estudante" user={user}
                items={SECTIONS} section={section} onNavigate={setSection} onLogout={onLogout}>
                {page}
            </UserLayout>
            <Toast key={toast?.id} toast={toast} onClose={closeToast} />
        </>
    );
}