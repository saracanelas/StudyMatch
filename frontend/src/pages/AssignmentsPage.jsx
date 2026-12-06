import { useEffect, useState } from "react";
import { GROUP_MODES, archiveAssignment, createAssignment, getUnitAssignments, renameAssignment } from "../api";
import { Button, Card, CountPill, ErrorBanner, Field, Notice, PageHeader, SectionTitle, SelectField } from "../components/ui";
import { BookIcon, GroupsIcon, InfoIcon, PlusIcon } from "../components/Icons";
import { cx } from "../components/cx";
import { STATUS_LABELS, academicYearOf, isArchived } from "../components/assignments";

const MAX_NAME_LENGTH = 60;

/** "Por roles · grupos de 4", "Cold start · grupos de 3" or "Sem configuração". */
function configurationText(assignment) {
    if (!assignment.mode) return "Sem configuração";
    const mode = assignment.mode === GROUP_MODES.COLD_START ? "Cold start" : "Por roles";
    return `${mode} · grupos de ${assignment.groupSize}`;
}

/** One assignment of the list, with its state, configuration, number of groups and actions. */
function AssignmentRow({ assignment, canManage, onOpen, onRename, onArchive }) {
    const status = STATUS_LABELS[assignment.status];
    const archived = isArchived(assignment);
    return (
        <li className="flex flex-col gap-3 border-b border-line px-4 py-3.5 last:border-b-0 lg:flex-row lg:items-center">
            <div className="flex-1">
                <p className="flex flex-wrap items-center gap-2 text-sm font-semibold">
                    {assignment.name}
                    <CountPill tone={status.tone}>{status.label}</CountPill>
                </p>
                <p className="mt-1 text-xs text-muted">
                    {configurationText(assignment)} · {assignment.numberOfGroups} grupo(s)
                    {assignment.createdBy && ` · criado por ${assignment.createdBy}`}
                </p>
            </div>
            <div className="flex flex-wrap gap-2">
                <Button size="sm" onClick={() => onOpen(assignment, "groups")}>
                    <GroupsIcon size={15} /> Configuração
                </Button>
                <Button size="sm" onClick={() => onOpen(assignment, "savedGroups")}>
                    <BookIcon size={15} /> Grupos
                </Button>
                {canManage && !archived && (
                    <>
                        <Button size="sm" onClick={() => onRename(assignment)}>Mudar nome</Button>
                        <Button size="sm" variant="danger" onClick={() => onArchive(assignment)}>Arquivar</Button>
                    </>
                )}
            </div>
        </li>
    );
}

/**
 * Page of the group assignments (trabalhos) of a curricular unit. The teacher sees the assignments of the current
 * academic year, creates new ones, renames and archives them, and opens the configuration and the groups of each
 * one. The "Arquivados" tab shows, by academic year, the archived assignments and those of past years, which can
 * only be consulted. With `isAdmin` the page only consults: the assignments belong to the teacher.
 * `onOpen(assignment, section)` opens the configuration ("groups") or the groups ("savedGroups") of an assignment.
 */
export default function AssignmentsPage({ units, onNotify, onOpen, isAdmin = false, initialUnitId = "" }) {
    const [unitId, setUnitId] = useState(initialUnitId ? String(initialUnitId) : "");
    const [assignments, setAssignments] = useState([]);
    const [tab, setTab] = useState("current");
    const [newName, setNewName] = useState("");
    const [isLoading, setIsLoading] = useState(Boolean(initialUnitId));
    const [isCreating, setIsCreating] = useState(false);
    const [error, setError] = useState("");

    const currentYear = academicYearOf();
    const current = assignments.filter((assignment) => !isArchived(assignment));
    const archived = assignments.filter(isArchived);
    // The archived ones by academic year, newest first (the backend already sends them in that order)
    const archivedYears = [...new Set(archived.map((assignment) => assignment.academicYear))];
    const selectedUnit = units.find((unit) => String(unit.id) === String(unitId));

    /** Selects a unit and loads its assignments of every year. */
    async function handleSelectUnit(id) {
        setUnitId(id);
        setAssignments([]);
        setError("");
        if (!id) return;
        setIsLoading(true);
        try {
            setAssignments(await getUnitAssignments(id, true));
        } catch (err) {
            setError(err.message);
        } finally {
            setIsLoading(false);
        }
    }

    // Coming back from an assignment, the page opens again on the same unit
    useEffect(() => {
        if (!initialUnitId) return undefined;
        let cancelled = false;
        getUnitAssignments(initialUnitId, true)
            .then((loaded) => { if (!cancelled) setAssignments(loaded); })
            .catch((err) => { if (!cancelled) setError(err.message); })
            .finally(() => { if (!cancelled) setIsLoading(false); });
        return () => { cancelled = true; };
        // Only when the page opens: later changes come from the select
        // eslint-disable-next-line react-hooks/exhaustive-deps
    }, []);

    /** Replaces one assignment of the list by its new version. */
    function replaceAssignment(updated) {
        setAssignments((list) => list.map((item) => (item.idAssignment === updated.idAssignment ? updated : item)));
    }

    async function handleCreate(event) {
        event.preventDefault();
        const name = newName.trim();
        if (!name) {
            setError("Indique o nome do trabalho");
            return;
        }
        setIsCreating(true);
        setError("");
        try {
            const created = await createAssignment(unitId, name);
            setAssignments((list) => [...list, created]);
            setNewName("");
            setTab("current");
            onNotify("success", `Trabalho “${created.name}” criado. Já pode criar a configuração de grupos.`);
        } catch (err) {
            setError(err.message);
        } finally {
            setIsCreating(false);
        }
    }

    async function handleRename(assignment) {
        const answer = window.prompt("Novo nome do trabalho:", assignment.name);
        if (answer === null || answer.trim() === "" || answer.trim() === assignment.name) return;
        try {
            replaceAssignment(await renameAssignment(assignment.idAssignment, answer.trim()));
            onNotify("success", "Nome do trabalho alterado.");
        } catch (err) {
            onNotify("error", err.message);
        }
    }

    async function handleArchive(assignment) {
        const confirmed = window.confirm(
            `O trabalho “${assignment.name}” vai ser arquivado: deixa de aparecer na lista do ano e a configuração, ` +
                "as preferências e os grupos passam a só poder ser consultados. Não é possível desfazer. Deseja arquivar?"
        );
        if (!confirmed) return;
        try {
            replaceAssignment(await archiveAssignment(assignment.idAssignment));
            onNotify("success", `Trabalho “${assignment.name}” arquivado. Pode consultá-lo em “Arquivados”.`);
        } catch (err) {
            onNotify("error", err.message);
        }
    }

    const tabButton = (value, label, count) => (
        <button
            type="button"
            onClick={() => setTab(value)}
            className={cx(
                "flex items-center gap-2 rounded-md px-3 py-1.5 text-sm font-medium transition-colors",
                tab === value ? "bg-surface text-ink shadow-sm" : "text-muted hover:text-ink"
            )}
        >
            {label} <CountPill>{count}</CountPill>
        </button>
    );

    const rowProps = { canManage: !isAdmin, onOpen, onRename: handleRename, onArchive: handleArchive };

    return (
        <div className="mx-auto max-w-[1180px]">
            <PageHeader
                title="Trabalhos"
                description={
                    isAdmin
                        ? "Consulte os trabalhos de grupo de cada UC por ano letivo, incluindo os arquivados."
                        : `Crie os trabalhos de grupo das suas UCs no ano letivo ${currentYear} e abra a configuração e os grupos de cada um.`
                }
            />

            <Card className="mt-6">
                <SelectField label="Unidade curricular" value={unitId} onChange={(event) => handleSelectUnit(event.target.value)}>
                    <option value="">Escolha uma unidade curricular</option>
                    {units.map((unit) => (
                        <option key={unit.id} value={unit.id}>
                            {unit.code} · {unit.name}
                        </option>
                    ))}
                </SelectField>
            </Card>

            <div className="mt-4">
                <ErrorBanner message={error} />
            </div>

            {isLoading && <p className="py-12 text-center text-sm text-muted">A carregar os trabalhos…</p>}

            {selectedUnit && !isLoading && (
                <>
                    {!isAdmin && (
                        <form onSubmit={handleCreate} noValidate>
                            <Card className="mt-4 space-y-4">
                                <SectionTitle
                                    title="Novo trabalho"
                                    aside={`${selectedUnit.code} · ${currentYear}`}
                                    description="Cada trabalho tem a sua configuração, as suas preferências e os seus grupos. Ex.: “Projeto 1” em grupos de 4 e “Projeto 2” em grupos de 2."
                                />
                                <div className="flex flex-col gap-3 sm:flex-row sm:items-end">
                                    <div className="flex-1">
                                        <Field
                                            label="Nome do trabalho"
                                            value={newName}
                                            maxLength={MAX_NAME_LENGTH}
                                            placeholder="Ex.: Projeto 1"
                                            onChange={(event) => setNewName(event.target.value)}
                                        />
                                    </div>
                                    <Button type="submit" variant="primary" size="lg" disabled={isCreating}>
                                        <PlusIcon size={16} /> {isCreating ? "A criar…" : "Novo trabalho"}
                                    </Button>
                                </div>
                            </Card>
                        </form>
                    )}

                    <div className="mt-4 inline-flex gap-1 rounded-lg bg-page p-1">
                        {tabButton("current", `Ano letivo ${currentYear}`, current.length)}
                        {tabButton("archived", "Arquivados", archived.length)}
                    </div>

                    {tab === "current" && (
                        <Card className="mt-3">
                            {current.length === 0 ? (
                                <Notice icon={InfoIcon}>
                                    {isAdmin
                                        ? `A UC ${selectedUnit.code} não tem trabalhos abertos em ${currentYear}.`
                                        : `A UC ${selectedUnit.code} ainda não tem trabalhos em ${currentYear}. Crie o primeiro acima.`}
                                </Notice>
                            ) : (
                                <ul className="overflow-hidden rounded-lg border border-line">
                                    {current.map((assignment) => (
                                        <AssignmentRow key={assignment.idAssignment} assignment={assignment} {...rowProps} />
                                    ))}
                                </ul>
                            )}
                        </Card>
                    )}

                    {tab === "archived" && (
                        <Card className="mt-3 space-y-5">
                            {archived.length === 0 ? (
                                <Notice icon={InfoIcon}>A UC {selectedUnit.code} não tem trabalhos arquivados.</Notice>
                            ) : (
                                <>
                                    <p className="text-xs text-muted">
                                        Os trabalhos arquivados e os de anos letivos anteriores só podem ser consultados.
                                    </p>
                                    {archivedYears.map((year) => (
                                        <div key={year}>
                                            <h2 className="mb-2 text-sm font-semibold">Ano letivo {year}</h2>
                                            <ul className="overflow-hidden rounded-lg border border-line">
                                                {archived
                                                    .filter((assignment) => assignment.academicYear === year)
                                                    .map((assignment) => (
                                                        <AssignmentRow key={assignment.idAssignment} assignment={assignment} {...rowProps} />
                                                    ))}
                                            </ul>
                                        </div>
                                    ))}
                                </>
                            )}
                        </Card>
                    )}
                </>
            )}

            {!unitId && !isLoading && (
                <p className="mt-5 flex items-center gap-2 text-xs text-muted">
                    <InfoIcon size={14} />
                    {isAdmin ? "Escolha uma UC para ver os seus trabalhos." : "Escolha uma UC para ver ou criar os seus trabalhos."}
                </p>
            )}
        </div>
    );
}
