import { useState } from "react";
import { GROUP_MODES, createGroupConfiguration, deleteGroupConfiguration, getGroupConfiguration, getPreferenceCount, getUnitStudents } from "../api";
import { Button, Card, ErrorBanner, Field, Notice, PageHeader, SectionTitle } from "../components/ui";
import { BookIcon, CheckIcon, GroupsIcon, InfoIcon } from "../components/Icons";
import { cx } from "../components/cx";
import AssignmentPicker from "../components/AssignmentPicker";
import { assignmentLabel, isArchived } from "../components/assignments";

const MIN_STUDENTS = 2;
const MAX_STUDENTS = 10;

/** Returns `roles` with exactly `count` entries, keeping the ones already written. */
function resizeRoles(roles, count) {
    return Array.from({ length: count }, (_, index) => roles[index] ?? "");
}

/** The two ways of forming the groups, as the teacher sees them. */
const MODE_OPTIONS = [
    {
        mode: GROUP_MODES.ROLES,
        icon: GroupsIcon,
        title: "Por roles",
        description: "Define a role de cada membro; os alunos ordenam as roles e os grupos são equilibrados pelas notas.",
    },
    {
        mode: GROUP_MODES.COLD_START,
        icon: BookIcon,
        title: "Cold start (quiz inicial)",
        description: "Sem roles nem notas: os grupos são formados a partir dos perfis do quiz inicial, o mais variados possível.",
    },
];

/** Cards to choose how the groups are formed. */
function ModeChooser({ value, onChange }) {
    return (
        <fieldset>
            <legend className="mb-3 text-sm font-medium">Como quer formar os grupos?</legend>
            <div className="grid gap-3 sm:grid-cols-2">
                {MODE_OPTIONS.map((option) => {
                    const isSelected = value === option.mode;
                    const OptionIcon = option.icon;
                    return (
                        <label
                            key={option.mode}
                            className={cx(
                                "flex cursor-pointer gap-3 rounded-lg border p-4 transition-colors",
                                isSelected ? "border-brand bg-brand-soft" : "border-line bg-field hover:border-brand/50"
                            )}
                        >
                            <input
                                type="radio"
                                name="group-mode"
                                checked={isSelected}
                                onChange={() => onChange(option.mode)}
                                className="sr-only"
                            />
                            <OptionIcon size={18} className={cx("mt-0.5 shrink-0", isSelected ? "text-brand" : "text-muted")} />
                            <span>
                                <span className="block text-sm font-semibold">{option.title}</span>
                                <span className="mt-1 block text-xs leading-relaxed text-muted">{option.description}</span>
                            </span>
                        </label>
                    );
                })}
            </div>
        </fieldset>
    );
}

/**
 * Page where the teacher picks a curricular unit and one of its group assignments (trabalhos), and chooses how the
 * groups of that assignment are formed: by roles (number of students and the role of each member) or in cold start
 * mode (only the number of students).
 * A configuration cannot be changed once submitted: the teacher of the unit or the administrator deletes it (with
 * every student answer and the saved groups) so a new one can be created (issue #104). With `isAdmin` the page
 * only consults and deletes: creating is the teacher's work. An archived assignment can only be consulted.
 * `initialSelection` ({ unitId, assignmentId }) opens the page with an assignment already chosen.
 */
export default function GroupConfigurationPage({ units, onNotify, isAdmin = false, initialSelection = null }) {
    const [assignment, setAssignment] = useState(null); // the chosen assignment, or null
    const [savedConfiguration, setSavedConfiguration] = useState(null); // null = assignment has no configuration
    const [studentsInUnit, setStudentsInUnit] = useState(0);
    const [mode, setMode] = useState(GROUP_MODES.ROLES);
    const [numberOfStudents, setNumberOfStudents] = useState(MIN_STUDENTS);
    const [roles, setRoles] = useState(resizeRoles([], MIN_STUDENTS));
    const [isLoading, setIsLoading] = useState(false);
    const [isSubmitting, setIsSubmitting] = useState(false);
    const [formError, setFormError] = useState("");

    const assignmentId = assignment?.idAssignment;
    const archived = isArchived(assignment);
    const maxStudents = Math.min(MAX_STUDENTS, Math.max(studentsInUnit, MIN_STUDENTS));
    const isColdStart = mode === GROUP_MODES.COLD_START;

    function resetForm() {
        setMode(GROUP_MODES.ROLES);
        setNumberOfStudents(MIN_STUDENTS);
        setRoles(resizeRoles([], MIN_STUDENTS));
        setFormError("");
    }

    /** Selects an assignment and loads its configuration and how many students its unit has this year. */
    async function handleSelectAssignment(selected) {
        setAssignment(selected);
        setSavedConfiguration(null);
        resetForm();
        if (!selected) return;
        setIsLoading(true);
        try {
            const [configuration, students] = await Promise.all([
                getGroupConfiguration(selected.idAssignment),
                getUnitStudents(selected.idUnit),
            ]);
            setSavedConfiguration(configuration);
            setStudentsInUnit(students.length);
        } catch (error) {
            onNotify("error", error.message);
        } finally {
            setIsLoading(false);
        }
    }

    /** Changes the number of students and adds or removes role fields to match. */
    function handleNumberChange(value) {
        setNumberOfStudents(value);
        const count = Number(value);
        if (Number.isInteger(count) && count >= MIN_STUDENTS && count <= MAX_STUDENTS) {
            setRoles((currentRoles) => resizeRoles(currentRoles, count));
        }
    }

    function handleRoleChange(index, value) {
        setRoles((currentRoles) => currentRoles.map((role, i) => (i === index ? value : role)));
    }

    /** Checks the form in the browser and returns an error message, or null if it is valid. */
    function validate() {
        const count = Number(numberOfStudents);
        if (!Number.isInteger(count) || count < MIN_STUDENTS || count > MAX_STUDENTS) {
            return `O número de alunos tem de ser um número inteiro entre ${MIN_STUDENTS} e ${MAX_STUDENTS}`;
        }
        if (studentsInUnit < count) {
            return `A UC tem ${studentsInUnit} aluno(s) associado(s); não é possível formar grupos de ${count} alunos`;
        }
        if (!isColdStart && roles.some((role) => role.trim() === "")) {
            return "Todas as roles têm de ser preenchidas";
        }
        return null;
    }

    /** Validates, asks for confirmation (the configuration is final) and creates it. */
    async function handleSubmit(event) {
        event.preventDefault();
        const validationError = validate();
        setFormError(validationError ?? "");
        if (validationError) return;
        const confirmed = window.confirm(
            "Depois de submetida, a configuração não pode ser alterada. Para a mudar terá de a eliminar " +
                "(juntamente com as preferências dos alunos) e criar uma nova. Deseja submeter?"
        );
        if (!confirmed) return;
        setIsSubmitting(true);
        try {
            const saved = await createGroupConfiguration(assignmentId, {
                mode,
                numberOfStudents: Number(numberOfStudents),
                roles: roles.map((role) => role.trim()),
            });
            setSavedConfiguration(saved);
            onNotify(
                "success",
                isColdStart
                    ? "Configuração cold start criada. Os alunos da UC foram avisados para responderem ao quiz inicial."
                    : "Configuração de grupos criada. Os alunos da UC foram notificados."
            );
        } catch (error) {
            setFormError(error.message);
        } finally {
            setIsSubmitting(false);
        }
    }

    /**
     * Teacher or administrator: says how many students already submitted preferences, asks for confirmation and
     * deletes the configuration, the preferences and the groups, so a new one can be made.
     */
    async function handleDelete() {
        try {
            let message = "A configuração e os grupos deste trabalho serão eliminados.";
            if (savedConfiguration.mode !== GROUP_MODES.COLD_START) {
                const count = await getPreferenceCount(assignmentId);
                const answered = count === 1 ? "1 aluno já indicou preferências." : `${count} alunos já indicaram preferências.`;
                message = `${answered} A configuração, as preferências e os grupos serão eliminados.`;
            }
            if (!window.confirm(`${message} Os alunos da UC serão notificados. Deseja eliminar?`)) return;
            await deleteGroupConfiguration(assignmentId);
            setSavedConfiguration(null);
            resetForm();
            onNotify(
                "success",
                isAdmin
                    ? "Configuração eliminada e alunos notificados. O docente da UC já pode criar uma nova."
                    : "Configuração eliminada e alunos notificados. Já pode criar uma nova."
            );
        } catch (error) {
            onNotify("error", error.message);
        }
    }

    return (
        <div className="mx-auto max-w-[880px]">
            <PageHeader
                title="Configuração de grupos"
                description={
                    isAdmin
                        ? "Consulte, para cada trabalho, a configuração de grupos criada pelo docente e elimine-a se for preciso."
                        : "Defina, para cada trabalho, quantos alunos tem cada grupo e se os grupos são formados por roles ou pelo quiz inicial (cold start)."
                }
            />

            <Card className="mt-6">
                <AssignmentPicker
                    units={units}
                    onChange={handleSelectAssignment}
                    onError={(message) => onNotify("error", message)}
                    initialSelection={initialSelection}
                />
            </Card>

            {isLoading && <p className="py-12 text-center text-sm text-muted">A carregar a configuração…</p>}

            {assignment && !isLoading && archived && (
                <div className="mt-4">
                    <Notice icon={InfoIcon}>
                        O trabalho “{assignment.name}” ({assignment.academicYear}) está arquivado: a configuração só pode ser
                        consultada.
                    </Notice>
                </div>
            )}

            {assignment && !isLoading && savedConfiguration && (
                <Card className="mt-4 space-y-6">
                    <SectionTitle
                        title="Configuração submetida"
                        aside={`${assignmentLabel(assignment)} · final`}
                        description={
                            archived
                                ? "Configuração com que os grupos deste trabalho foram formados."
                                : "Esta configuração não pode ser alterada. Para a mudar, elimine-a (juntamente com as preferências dos alunos e os grupos) e crie uma nova."
                        }
                    />
                    <div className="flex items-center gap-3 rounded-lg bg-page px-4 py-3">
                        <span className="grid size-9 place-items-center rounded-lg bg-brand-soft text-brand">
                            <GroupsIcon size={18} />
                        </span>
                        <p className="text-sm">
                            <span className="text-[22px] font-semibold">{savedConfiguration.numberOfStudents}</span>
                            <span className="ml-2 text-muted">alunos por grupo</span>
                        </p>
                    </div>
                    {savedConfiguration.mode === GROUP_MODES.COLD_START ? (
                        <Notice icon={BookIcon}>
                            <strong>Cold start (quiz inicial).</strong> Sem roles: os grupos são formados a partir dos perfis do
                            quiz inicial, o mais variados possível. Os alunos que não responderam ao quiz preenchem os lugares que
                            sobram. {isAdmin ? "Os grupos formados aparecem em “Grupos formados”." : "Forme e guarde os grupos em “Grupos formados”."}
                        </Notice>
                    ) : (
                        <div>
                            <p className="mb-2 text-sm font-medium">Role de cada membro</p>
                            <ol className="overflow-hidden rounded-lg border border-line">
                                {savedConfiguration.roles.map((role, index) => (
                                    <li key={index} className="flex items-center gap-3 border-b border-line px-4 py-3 text-sm last:border-b-0">
                                        <span className="grid size-6 place-items-center rounded-md bg-page text-xs font-semibold text-muted">{index + 1}</span>
                                        {role}
                                    </li>
                                ))}
                            </ol>
                        </div>
                    )}
                    {!archived && (
                        <div className="flex justify-end border-t border-line pt-5">
                            <Button variant="danger" onClick={handleDelete}>Eliminar configuração</Button>
                        </div>
                    )}
                </Card>
            )}

            {assignment && !isLoading && !savedConfiguration && (isAdmin || archived) && (
                <Card className="mt-4">
                    <Notice icon={InfoIcon}>
                        {archived
                            ? `O trabalho “${assignment.name}” não tem configuração de grupos.`
                            : `O trabalho “${assignment.name}” ainda não tem configuração de grupos. A configuração é criada pelo docente da UC.`}
                    </Notice>
                </Card>
            )}

            {assignment && !isLoading && !savedConfiguration && !isAdmin && !archived && (
                <form onSubmit={handleSubmit} noValidate>
                    <Card className="mt-4 space-y-6">
                        <SectionTitle
                            title="Nova configuração"
                            aside={`${studentsInUnit} aluno(s) na UC`}
                            description={`O trabalho “${assignment.name}” ainda não tem configuração de grupos. Depois de submetida, os alunos da UC são notificados.`}
                        />
                        {studentsInUnit < MIN_STUDENTS && (
                            <Notice tone="rose" icon={InfoIcon}>
                                A UC precisa de pelo menos {MIN_STUDENTS} alunos associados para formar grupos. Associe alunos em
                                “Alunos das UCs”.
                            </Notice>
                        )}
                        <ModeChooser value={mode} onChange={setMode} />
                        <Field
                            label={`Número de alunos por grupo (${MIN_STUDENTS}–${maxStudents})`}
                            type="number"
                            min={MIN_STUDENTS}
                            max={maxStudents}
                            value={numberOfStudents}
                            onChange={(event) => handleNumberChange(event.target.value)}
                        />
                        {isColdStart ? (
                            <Notice icon={BookIcon}>
                                Os alunos são avisados para responderem ao quiz inicial. Quando formar os grupos, cada grupo fica
                                com perfis o mais variados possível (num grupo de 5, idealmente um de cada). Os perfis nunca são
                                mostrados aos alunos.
                            </Notice>
                        ) : (
                            <fieldset className="space-y-3">
                                <legend className="mb-3 text-sm font-medium">Role de cada membro</legend>
                                {roles.map((role, index) => (
                                    <div key={index} className="flex items-center gap-3">
                                        <span className="grid size-8 shrink-0 place-items-center rounded-md bg-page text-xs font-semibold text-muted">
                                            {index + 1}
                                        </span>
                                        <input
                                            value={role}
                                            maxLength={50}
                                            aria-label={`Role do membro ${index + 1}`}
                                            placeholder="Ex.: Líder, Programador, Tester"
                                            onChange={(event) => handleRoleChange(index, event.target.value)}
                                            className="h-11 w-full rounded-lg border border-line bg-field px-3.5 text-sm outline-none transition focus:border-brand focus:ring-3 focus:ring-brand/15"
                                        />
                                    </div>
                                ))}
                            </fieldset>
                        )}
                        <ErrorBanner message={formError} />
                        <div className="flex flex-col gap-3 border-t border-line pt-5 sm:flex-row sm:items-center sm:justify-between">
                            <p className="text-xs text-muted">Depois de submetida, a configuração não pode ser alterada.</p>
                            <Button type="submit" variant="primary" disabled={isSubmitting}>
                                <CheckIcon size={16} strokeWidth={2.4} /> {isSubmitting ? "A submeter…" : "Submeter configuração"}
                            </Button>
                        </div>
                    </Card>
                </form>
            )}

            {!assignment && !isLoading && (
                <p className="mt-5 flex items-center gap-2 text-xs text-muted">
                    <InfoIcon size={14} />
                    {isAdmin
                        ? "Escolha uma UC e um trabalho para ver a sua configuração de grupos."
                        : "Escolha uma UC e um trabalho para ver ou criar a sua configuração de grupos. Os trabalhos criam-se em “Trabalhos”."}
                </p>
            )}
        </div>
    );
}
