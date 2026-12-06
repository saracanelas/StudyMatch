import { useState } from "react";
import { GROUP_MODES, deleteSavedGroups, getColdStartDistribution, getGroupConfiguration, getSavedGroups, saveGroups } from "../api";
import { QUIZ_ROLES } from "../data/quizQuestions";
import { Button, Card, CountPill, ErrorBanner, Notice, PageHeader, SectionTitle } from "../components/ui";
import { formatGrade } from "../components/format";
import { BookIcon, CheckIcon, GroupsIcon, InfoIcon } from "../components/Icons";
import { downloadCsv, groupsCsvName, groupsToCsv } from "../components/exportCsv";
import AssignmentPicker from "../components/AssignmentPicker";
import { assignmentLabel, isArchived } from "../components/assignments";

/** "3 de dezembro de 2026, 10:00" */
function formatDateTime(value) {
    return new Date(value).toLocaleString("pt-PT", { dateStyle: "long", timeStyle: "short" });
}

/**
 * One group with its members. With roles: the role of each member, the preference rank and the averages.
 * In cold start mode: the quiz profile of each member instead, without averages (there are no grades).
 */
function GroupCard({ group, isColdStart }) {
    return (
        <Card className="space-y-3">
            <h2 className="flex items-center gap-2.5 text-base font-semibold">
                <GroupsIcon size={17} className="text-brand" /> Grupo {group.groupNumber}
                {!isColdStart && <CountPill tone="brand">média {formatGrade(group.gradeAverage)}</CountPill>}
                {isColdStart && <CountPill>{group.members.length} alunos</CountPill>}
            </h2>
            <table className="w-full text-sm">
                <thead>
                    <tr className="border-b border-line text-left text-xs text-muted">
                        <th className="py-2 font-medium">Aluno</th>
                        <th className="py-2 font-medium">{isColdStart ? "Perfil do quiz" : "Role"}</th>
                        {!isColdStart && <th className="py-2 text-right font-medium">Média</th>}
                    </tr>
                </thead>
                <tbody>
                    {group.members.map((member) => (
                        <tr key={member.studentNumber} className="border-b border-line last:border-b-0">
                            <td className="py-2">
                                <span className="font-medium">{member.nameStudent ?? "—"}</span>
                                <span className="ml-2 text-xs text-muted">{member.studentNumber}</span>
                            </td>
                            <td className="py-2">
                                {isColdStart ? (
                                    member.role ? (
                                        QUIZ_ROLES[member.role]?.label ?? member.role
                                    ) : (
                                        <span className="italic text-muted">sem quiz</span>
                                    )
                                ) : (
                                    <>
                                        {member.role ?? <span className="italic text-muted">sem role</span>}
                                        {member.preferenceRank && (
                                            <span className="ml-2 text-xs text-muted">({member.preferenceRank}.ª escolha)</span>
                                        )}
                                    </>
                                )}
                            </td>
                            {!isColdStart && <td className="py-2 text-right tabular-nums">{formatGrade(member.gradeAverage)}</td>}
                        </tr>
                    ))}
                </tbody>
            </table>
        </Card>
    );
}

/**
 * Page where the teacher picks a curricular unit and one of its group assignments (trabalhos), forms and saves the
 * groups of that assignment and consults them. With roles it shows the
 * role of each member; in cold start mode it shows first a preview of the groups formed from the quiz profiles, and
 * then the profile of each member. Once saved the groups do not change: the teacher of the unit or the administrator
 * deletes them so they are formed again, with the same configuration and preferences (issue #104). With `isAdmin`
 * the page only consults and deletes: forming the groups is the teacher's work. The groups of an archived assignment
 * can only be consulted (and exported). `initialSelection` ({ unitId, assignmentId }) opens the page with an
 * assignment already chosen.
 */
export default function SavedGroupsPage({ units, onNotify, isAdmin = false, initialSelection = null }) {
    const [assignment, setAssignment] = useState(null); // the chosen assignment, or null
    const [saved, setSaved] = useState(null); // { savedAt, groups } of the chosen assignment
    const [configuration, setConfiguration] = useState(null); // { mode, ... }, or null without configuration
    const [preview, setPreview] = useState(null); // cold start groups not saved yet
    const [isLoading, setIsLoading] = useState(false);
    const [isSaving, setIsSaving] = useState(false);
    const [error, setError] = useState("");

    const assignmentId = assignment?.idAssignment;
    const archived = isArchived(assignment);
    const hasGroups = saved && saved.groups.length > 0;
    const isColdStart = configuration?.mode === GROUP_MODES.COLD_START;

    /** Loads the cold start preview; shows the error (e.g. no students) without hiding the rest of the page. */
    async function loadPreview(id) {
        try {
            setPreview(await getColdStartDistribution(id));
        } catch (err) {
            setPreview(null);
            setError(err.message);
        }
    }

    /** Selects an assignment and loads its configuration and saved groups (and, in cold start, the preview). */
    async function handleSelectAssignment(selected) {
        setAssignment(selected);
        setSaved(null);
        setConfiguration(null);
        setPreview(null);
        setError("");
        if (!selected) return;
        setIsLoading(true);
        try {
            const id = selected.idAssignment;
            const [savedGroups, assignmentConfiguration] = await Promise.all([getSavedGroups(id), getGroupConfiguration(id)]);
            setSaved(savedGroups);
            setConfiguration(assignmentConfiguration);
            const canPreview = !isArchived(selected) && savedGroups.groups.length === 0;
            if (assignmentConfiguration?.mode === GROUP_MODES.COLD_START && canPreview) {
                await loadPreview(id);
            }
        } catch (err) {
            setError(err.message);
        } finally {
            setIsLoading(false);
        }
    }

    /** Asks for confirmation (the groups are final), then forms and saves them. */
    async function handleSave() {
        const confirmed = window.confirm(
            (isColdStart
                ? "Os grupos vão ser formados com os perfis do quiz e os alunos atuais e guardados como resultado final. "
                : "Os grupos vão ser formados com as preferências, notas e alunos atuais e guardados como resultado final. ") +
                "Para os formar de novo terá de os eliminar. Deseja continuar?"
        );
        if (!confirmed) return;
        setIsSaving(true);
        setError("");
        try {
            setSaved(await saveGroups(assignmentId));
            setPreview(null);
            onNotify("success", "Grupos formados e guardados.");
        } catch (err) {
            setError(err.message);
            onNotify("error", "Não foi possível guardar os grupos.");
        } finally {
            setIsSaving(false);
        }
    }

    /** Teacher or administrator: deletes the saved groups (not the configuration) so they can be formed again. */
    async function handleDelete() {
        const confirmed = window.confirm(
            "Os grupos deste trabalho serão eliminados. A configuração e as preferências mantêm-se. " +
                "Os alunos da UC serão notificados. Deseja eliminar?"
        );
        if (!confirmed) return;
        try {
            await deleteSavedGroups(assignmentId);
            setSaved({ savedAt: null, groups: [] });
            onNotify(
                "success",
                isAdmin
                    ? "Grupos eliminados e alunos notificados. O docente da UC já os pode formar de novo."
                    : "Grupos eliminados e alunos notificados. Já os pode formar de novo."
            );
            if (isColdStart) {
                await loadPreview(assignmentId);
            }
        } catch (err) {
            onNotify("error", err.message);
        }
    }

    // Exports the saved groups of the chosen assignment to a CSV file, e.g. "grupos-ES-projeto-1-2026-27.csv"
    function handleExport() {
        const csv = groupsToCsv(saved.groups, isColdStart);
        downloadCsv(groupsCsvName(assignment), csv);
        onNotify("success", "Ficheiro exportado.");
    }

    const answeredQuiz = preview ? preview.numberOfStudents - preview.studentsWithoutQuiz.length : 0;

    return (
        <div className="mx-auto max-w-[1180px]">
            <PageHeader
                title="Grupos formados"
                description={
                    isAdmin
                        ? "Consulte os grupos guardados de cada trabalho, com os alunos e a role (ou o perfil do quiz) de cada um, e elimine-os se for preciso."
                        : "Forme e guarde os grupos de um trabalho como resultado final e consulte os alunos e a role (ou o perfil do quiz) de cada um."
                }
            />

            <Card className="mt-6">
                <AssignmentPicker
                    units={units}
                    onChange={handleSelectAssignment}
                    onError={setError}
                    initialSelection={initialSelection}
                />
            </Card>

            <div className="mt-4">
                <ErrorBanner message={error} />
            </div>

            {isLoading && <p className="py-12 text-center text-sm text-muted">A carregar os grupos…</p>}

            {assignment && !isLoading && saved && !hasGroups && archived && (
                <Card className="mt-4">
                    <Notice icon={InfoIcon}>
                        O trabalho “{assignment.name}” ({assignment.academicYear}) está arquivado e não tem grupos guardados.
                    </Notice>
                </Card>
            )}

            {assignment && !isLoading && saved && !hasGroups && !archived && (
                <Card className="mt-4 space-y-5">
                    <SectionTitle
                        title="Grupos ainda não guardados"
                        aside={isColdStart ? `${assignmentLabel(assignment)} · cold start` : assignmentLabel(assignment)}
                        description={
                            isColdStart
                                ? "Enquanto não forem guardados, os grupos mudam sempre que os alunos da UC ou as respostas ao quiz mudam."
                                : "Enquanto não forem guardados, os grupos mudam sempre que as preferências, as notas ou os alunos da UC mudam."
                        }
                    />
                    {isColdStart && preview && (
                        <Notice icon={BookIcon} tone={preview.studentsWithoutQuiz.length > 0 ? "rose" : "note"}>
                            <strong>
                                {answeredQuiz} de {preview.numberOfStudents} aluno(s) responderam ao quiz inicial.
                            </strong>{" "}
                            {preview.studentsWithoutQuiz.length > 0
                                ? "Os que ainda não responderam entram sem perfil e preenchem os lugares que sobram." +
                                  (isAdmin ? "" : " Se puder, espere que respondam antes de guardar.")
                                : "Os grupos abaixo são os que vão ser guardados."}
                        </Notice>
                    )}
                    {isAdmin ? (
                        <Notice icon={InfoIcon}>
                            Os grupos são formados e guardados pelo docente da UC. Depois de guardados aparecem aqui.
                        </Notice>
                    ) : (
                        <>
                            <Notice icon={InfoIcon}>
                                Ao guardar, os grupos são formados com os dados atuais e passam a ser o resultado final: os alunos
                                passam a ver o seu grupo e os colegas (nunca {isColdStart ? "os perfis do quiz" : "as roles"}).
                            </Notice>
                            <div className="flex justify-end border-t border-line pt-5">
                                <Button variant="primary" onClick={handleSave} disabled={isSaving}>
                                    <CheckIcon size={16} strokeWidth={2.4} /> {isSaving ? "A formar os grupos…" : "Formar e guardar grupos"}
                                </Button>
                            </div>
                        </>
                    )}
                </Card>
            )}

            {assignment && !isLoading && !hasGroups && isColdStart && preview && (
                <>
                    <p className="mt-4 text-sm text-muted">
                        Pré-visualização: {preview.numberOfGroups} grupo(s) de {preview.groupSize} aluno(s) (ainda não guardados).
                    </p>
                    <div className="mt-3 grid gap-4 lg:grid-cols-2">
                        {preview.groups.map((group) => (
                            <GroupCard key={group.groupNumber} group={group} isColdStart />
                        ))}
                    </div>
                </>
            )}

            {assignment && !isLoading && hasGroups && (
                <>
                    <div className="mt-4 flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
                        <p className="text-sm text-muted">
                            {saved.groups.length} grupo(s) guardado(s) em {formatDateTime(saved.savedAt)}
                            {isColdStart && " a partir do quiz inicial (cold start)"}.
                            {archived && " Trabalho arquivado: os grupos só podem ser consultados."}
                        </p>
                        <Button variant="secondary" onClick={handleExport}>
                            Exportar CSV
                        </Button>
                    </div>
                    <div className="mt-3 grid gap-4 lg:grid-cols-2">
                        {saved.groups.map((group) => (
                            <GroupCard key={group.groupNumber} group={group} isColdStart={isColdStart} />
                        ))}
                    </div>
                    {!archived && (
                        <Card className="mt-4 flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
                            <p className="text-xs text-muted">
                                {isAdmin
                                    ? "Ao eliminar os grupos, o docente da UC pode formá-los de novo."
                                    : "Ao eliminar os grupos, a configuração e as preferências mantêm-se e pode formá-los de novo."}
                            </p>
                            <Button variant="danger" onClick={handleDelete}>
                                Eliminar grupos
                            </Button>
                        </Card>
                    )}
                </>
            )}

            {!assignment && !isLoading && (
                <p className="mt-5 flex items-center gap-2 text-xs text-muted">
                    <InfoIcon size={14} />
                    {isAdmin
                        ? "Escolha uma UC e um trabalho para ver os seus grupos."
                        : "Escolha uma UC e um trabalho para ver ou guardar os seus grupos."}
                </p>
            )}
        </div>
    );
}
