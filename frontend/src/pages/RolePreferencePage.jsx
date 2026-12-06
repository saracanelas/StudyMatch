import { useEffect, useState } from "react";
import {
    ASSIGNMENT_STATUS,
    GROUP_MODES,
    getAvailableRoles,
    getNotifications,
    getRolePreference,
    getStudentAssignments,
    markNotificationAsRead,
    submitRolePreference,
} from "../api";
import { Button, Card, CountPill, ErrorBanner, Notice, PageHeader, SectionTitle, SelectField } from "../components/ui";
import { cx } from "../components/cx";
import { BellIcon, CheckIcon, ChevronDownIcon, InfoIcon } from "../components/Icons";
import { assignmentLabel } from "../components/assignments";

/** Returns a copy of `list` with the item at `from` moved to position `to`. */
function moveItem(list, from, to) {
    const copy = [...list];
    const [item] = copy.splice(from, 1);
    copy.splice(to, 0, item);
    return copy;
}

/**
 * Questionnaire where a student orders the roles of a group assignment (trabalho) from most to least wanted.
 * The student only sees the assignments by roles of this academic year, of the units they belong to, and their
 * notifications. Each assignment has its own preferences. Once the groups of an assignment are formed the
 * preferences can only be seen. `studentNumber` is always the one of the logged-in student.
 */
export default function RolePreferencePage({ studentNumber, onNotify }) {
    const [isLoadingStudent, setIsLoadingStudent] = useState(true);
    const [assignments, setAssignments] = useState([]);
    const [notifications, setNotifications] = useState([]);
    const [selectedId, setSelectedId] = useState("");
    const [availableRoles, setAvailableRoles] = useState([]);
    const [ranking, setRanking] = useState(null); // null until the questionnaire is opened
    const [hasSubmitted, setHasSubmitted] = useState(false);
    const [draggedIndex, setDraggedIndex] = useState(null);
    const [error, setError] = useState("");

    const unreadCount = notifications.filter((notification) => !notification.read).length;
    const selected = assignments.find((assignment) => String(assignment.idAssignment) === String(selectedId));
    const groupsFormed = selected?.status === ASSIGNMENT_STATUS.GROUPS_FORMED;

    useEffect(() => {
        let cancelled = false;
        Promise.all([getStudentAssignments(studentNumber, GROUP_MODES.ROLES), getNotifications(studentNumber)])
            .then(([studentAssignments, studentNotifications]) => {
                if (cancelled) return;
                setAssignments(studentAssignments);
                setNotifications(studentNotifications);
            })
            .catch((err) => { if (!cancelled) setError(err.message); })
            .finally(() => { if (!cancelled) setIsLoadingStudent(false); });
        return () => { cancelled = true; };
    }, [studentNumber]);

    async function handleMarkAsRead(notificationId) {
        try {
            const updated = await markNotificationAsRead(studentNumber, notificationId);
            setNotifications((current) => current.map((n) => (n.idNotification === notificationId ? updated : n)));
        } catch (err) {
            onNotify("error", err.message);
        }
    }

    /** Loads the roles of the assignment and the ranking the student already submitted, if any. */
    async function handleOpenAssignment(assignmentId) {
        setSelectedId(assignmentId);
        setError("");
        setRanking(null);
        if (!assignmentId) return;
        try {
            const roles = await getAvailableRoles(assignmentId);
            const savedRanking = await getRolePreference(assignmentId, studentNumber);
            // Use the saved order only if it still matches the current roles of the assignment
            const savedIsCurrent =
                savedRanking && savedRanking.length === roles.length && roles.every((role) => savedRanking.includes(role));
            setAvailableRoles(roles);
            setRanking(savedIsCurrent ? savedRanking : roles);
            setHasSubmitted(Boolean(savedRanking));
            if (savedRanking && !savedIsCurrent) {
                setError("As roles do trabalho mudaram desde a última submissão. Ordena-as de novo.");
            }
        } catch (err) {
            setError(err.message);
        }
    }

    function handleDrop(targetIndex) {
        if (draggedIndex !== null && draggedIndex !== targetIndex) {
            setRanking((current) => moveItem(current, draggedIndex, targetIndex));
        }
        setDraggedIndex(null);
    }

    /** Checks that every role appears exactly once; returns an error message or null. */
    function validate() {
        if (new Set(ranking).size !== ranking.length) {
            return "Não podes repetir roles";
        }
        const missing = availableRoles.filter((role) => !ranking.includes(role));
        if (missing.length > 0 || ranking.length !== availableRoles.length) {
            return `Tens de ordenar todas as roles${missing.length ? `: faltam ${missing.join(", ")}` : ""}`;
        }
        return null;
    }

    async function handleSubmit() {
        const validationError = validate();
        setError(validationError ?? "");
        if (validationError) return;
        try {
            const saved = await submitRolePreference(selectedId, studentNumber, ranking);
            setRanking(saved);
            onNotify("success", hasSubmitted ? "Preferências atualizadas com sucesso." : "Preferências submetidas com sucesso.");
            setHasSubmitted(true);
        } catch (err) {
            setError(err.message);
        }
    }

    const arrowButton = "grid size-8 place-items-center rounded-md text-muted hover:bg-page hover:text-ink disabled:opacity-30 disabled:hover:bg-transparent";

    return (
        <div className="mx-auto max-w-[1180px]">
            <PageHeader
                title="Preferências de roles"
                description="Em cada trabalho de grupo, ordena as roles da que mais queres para a que menos queres."
            />

            <div className="mt-4">
                <ErrorBanner message={error} />
            </div>

            {isLoadingStudent && <p className="py-12 text-center text-sm text-muted">A carregar os teus dados…</p>}

            {!isLoadingStudent && (
                <div className="mt-2 grid items-start gap-4 xl:grid-cols-[minmax(0,1fr)_minmax(0,1.3fr)]">
                    <Card className="space-y-4">
                        <h2 className="flex items-center gap-2.5 text-base font-semibold">
                            <BellIcon size={17} className="text-brand" /> Notificações
                            <CountPill tone={unreadCount ? "rose" : "page"}>{unreadCount} por ler</CountPill>
                        </h2>
                        {notifications.length === 0 ? (
                            <p className="text-sm text-muted">Sem notificações.</p>
                        ) : (
                            <ul className="overflow-hidden rounded-lg border border-line">
                                {notifications.map((notification) => (
                                    <li
                                        key={notification.idNotification}
                                        className={cx(
                                            "flex items-start gap-3 border-b border-line px-4 py-3 last:border-b-0",
                                            notification.read ? "text-muted" : "bg-rose/40"
                                        )}
                                    >
                                        <span
                                            className={cx("mt-1.5 size-2 shrink-0 rounded-full", notification.read ? "bg-line" : "bg-brand")}
                                            aria-hidden="true"
                                        />
                                        <span className={cx("flex-1 text-[13px]", !notification.read && "font-medium")}>{notification.message}</span>
                                        {!notification.read && (
                                            <button
                                                type="button"
                                                onClick={() => handleMarkAsRead(notification.idNotification)}
                                                className="shrink-0 text-xs font-medium text-brand hover:underline"
                                            >
                                                Marcar como lida
                                            </button>
                                        )}
                                    </li>
                                ))}
                            </ul>
                        )}
                    </Card>

                    <Card className="space-y-5">
                        {assignments.length === 0 ? (
                            <Notice icon={InfoIcon}>Não tens nenhum trabalho de grupo com roles para ordenar.</Notice>
                        ) : (
                            <SelectField
                                label="Trabalho"
                                hint="Só aparecem os trabalhos deste ano letivo com a configuração de grupos por roles."
                                value={selectedId}
                                onChange={(event) => handleOpenAssignment(event.target.value)}
                            >
                                <option value="">Escolhe um trabalho</option>
                                {assignments.map((assignment) => (
                                    <option key={assignment.idAssignment} value={assignment.idAssignment}>
                                        {assignmentLabel(assignment)}
                                    </option>
                                ))}
                            </SelectField>
                        )}

                        {ranking && (
                            <>
                                <SectionTitle
                                    title="Ordena as roles"
                                    aside={hasSubmitted ? "Já submetido" : "Por submeter"}
                                    description="Da que mais queres (1) para a que menos queres. Arrasta ou usa as setas."
                                />
                                {groupsFormed && (
                                    <Notice icon={InfoIcon}>
                                        Os grupos deste trabalho já foram formados: as tuas preferências já não podem ser
                                        alteradas. Vê o teu grupo em “O meu grupo”.
                                    </Notice>
                                )}
                                <ol className="space-y-2">
                                    {ranking.map((role, index) => (
                                        <li
                                            key={role}
                                            draggable
                                            onDragStart={() => setDraggedIndex(index)}
                                            onDragOver={(event) => event.preventDefault()}
                                            onDrop={() => handleDrop(index)}
                                            onDragEnd={() => setDraggedIndex(null)}
                                            className={cx(
                                                "flex cursor-grab items-center gap-3 rounded-lg border border-line bg-field px-3 py-2.5",
                                                draggedIndex === index && "opacity-50"
                                            )}
                                        >
                                            <span
                                                className={cx(
                                                    "grid size-7 shrink-0 place-items-center rounded-md text-xs font-semibold",
                                                    index === 0 ? "bg-brand text-white" : "bg-page text-muted"
                                                )}
                                            >
                                                {index + 1}
                                            </span>
                                            <span className="flex-1 text-sm font-medium">{role}</span>
                                            <button
                                                type="button"
                                                aria-label={`Subir ${role}`}
                                                disabled={index === 0}
                                                onClick={() => setRanking((current) => moveItem(current, index, index - 1))}
                                                className={arrowButton}
                                            >
                                                <ChevronDownIcon size={16} className="rotate-180" />
                                            </button>
                                            <button
                                                type="button"
                                                aria-label={`Descer ${role}`}
                                                disabled={index === ranking.length - 1}
                                                onClick={() => setRanking((current) => moveItem(current, index, index + 1))}
                                                className={arrowButton}
                                            >
                                                <ChevronDownIcon size={16} />
                                            </button>
                                        </li>
                                    ))}
                                </ol>
                                <div className="flex justify-end border-t border-line pt-5">
                                    <Button variant="primary" onClick={handleSubmit} disabled={groupsFormed}>
                                        <CheckIcon size={16} strokeWidth={2.4} /> {hasSubmitted ? "Atualizar preferências" : "Submeter preferências"}
                                    </Button>
                                </div>
                            </>
                        )}
                    </Card>
                </div>
            )}
        </div>
    );
}