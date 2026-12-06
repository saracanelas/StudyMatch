import { ShortcutCard } from "../components/UserLayout";
import { ErrorBanner, PageHeader } from "../components/ui";
import { BookIcon, CapIcon, GroupsIcon, ShareIcon, SlidersIcon, TeacherIcon, UsersIcon } from "../components/Icons";

/** "1 curso" / "3 cursos". */
function plural(count, singular, pluralForm) {
    return `${count} ${count === 1 ? singular : pluralForm}`;
}

/**
 * Administrator's home page ("Visão geral"): a greeting and one card per section of the menu, like the
 * "Início" pages of the teacher and the student. The numbers come from the data AdminMenu already loads,
 * so they are only shown once it has finished loading.
 */
export default function AdminOverviewPage({ firstName, courses, units, students, teachers, admins, isLoading, loadError, onNavigate }) {
    const showStats = !isLoading && !loadError;

    const cards = [
        {
            section: "catalog",
            icon: CapIcon,
            title: "Cursos e UCs",
            description: "Crie e edite os cursos e as unidades curriculares de cada curso.",
            stat: `${plural(courses.length, "curso", "cursos")} · ${plural(units.length, "UC", "UCs")}`,
        },
        {
            section: "students",
            icon: UsersIcon,
            title: "Estudantes",
            description: "Registe estudantes, inscreva-os nas UCs e lance as notas.",
            stat: plural(students.length, "estudante", "estudantes"),
        },
        {
            section: "unitStudents",
            icon: ShareIcon,
            title: "Alunos das UCs",
            description: "Associe alunos às UCs e veja quem pertence a cada uma.",
        },
        {
            section: "teachers",
            icon: TeacherIcon,
            title: "Docentes",
            description: "Registe docentes e escolha as UCs que cada um leciona.",
            stat: plural(teachers.length, "docente", "docentes"),
        },
        {
            section: "groups",
            icon: GroupsIcon,
            title: "Configuração de grupos",
            description: "Consulte a configuração de grupos de cada UC e elimine-a se for preciso.",
        },
        {
            section: "savedGroups",
            icon: BookIcon,
            title: "Grupos formados",
            description: "Consulte os grupos guardados de cada UC e elimine-os se for preciso.",
        },
        {
            section: "admins",
            icon: SlidersIcon,
            title: "Administradores",
            description: "Consulte quem administra a plataforma e crie novos administradores.",
            stat: plural(admins.length, "administrador", "administradores"),
        },
    ];

    return (
        <div className="mx-auto max-w-[1180px]">
            <PageHeader title={`Olá, ${firstName}`} description="Escolha o que quer gerir na administração académica." />

            {loadError && (
                <div className="mt-4">
                    <ErrorBanner message={loadError} />
                </div>
            )}

            <div className="mt-6 grid gap-4 md:grid-cols-2 xl:grid-cols-3">
                {cards.map((card) => (
                    <ShortcutCard
                        key={card.section}
                        icon={card.icon}
                        title={card.title}
                        description={card.description}
                        stat={showStats ? card.stat : undefined}
                        onClick={() => onNavigate(card.section)}
                    />
                ))}
            </div>
        </div>
    );
}
