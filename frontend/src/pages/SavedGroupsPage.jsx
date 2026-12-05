import { useState } from "react";
import { deleteSavedGroups, getSavedGroups, saveGroups } from "../api";
import { Button, Card, CountPill, ErrorBanner, Notice, PageHeader, SectionTitle, SelectField } from "../components/ui";
import { formatGrade } from "../components/format";
import { CheckIcon, GroupsIcon, InfoIcon } from "../components/Icons";

/** "3 de dezembro de 2026, 10:00" */
function formatDateTime(value) {
    return new Date(value).toLocaleString("pt-PT", { dateStyle: "long", timeStyle: "short" });
}

/**
 * Page where the teacher saves the groups formed for a curricular unit and consults them, with the role of
 * each member. Once saved the groups are final: only the administrator can delete them so they are formed again.
 */
export default function SavedGroupsPage({ units, onNotify, canDelete = true }) {
    const [selectedUnitId, setSelectedUnitId] = useState("");
    const [saved, setSaved] = useState(null); // { savedAt, groups } of the selected unit
    const [isLoading, setIsLoading] = useState(false);
    const [isSaving, setIsSaving] = useState(false);
    const [error, setError] = useState("");

    const selectedUnit = units.find((unit) => String(unit.id) === String(selectedUnitId));
    const hasGroups = saved && saved.groups.length > 0;

    /** Selects a unit and loads its saved groups. */
    async function handleSelectUnit(unitId) {
        setSelectedUnitId(unitId);
        setSaved(null);
        setError("");
        if (!unitId) return;
        setIsLoading(true);
        try {
            setSaved(await getSavedGroups(unitId));
        } catch (err) {
            setError(err.message);
        } finally {
            setIsLoading(false);
        }
    }

    /** Asks for confirmation (the groups are final), then forms and saves them. */
    async function handleSave() {
        const confirmed = window.confirm(
            "Os grupos vão ser formados com as preferências, notas e alunos atuais e guardados como resultado final. " +
                "Depois disso só o administrador os pode eliminar. Deseja continuar?"
        );
        if (!confirmed) return;
        setIsSaving(true);
        setError("");
        try {
            setSaved(await saveGroups(selectedUnitId));
            onNotify("success", "Grupos formados e guardados.");
        } catch (err) {
            setError(err.message);
            onNotify("error", "Não foi possível guardar os grupos.");
        } finally {
            setIsSaving(false);
        }
    }

    /** Administrator: deletes the saved groups so they can be formed again. */
    async function handleDelete() {
        if (!window.confirm("Eliminar os grupos guardados desta UC? Os alunos deixam de ver o seu grupo.")) return;
        try {
            await deleteSavedGroups(selectedUnitId);
            setSaved({ savedAt: null, groups: [] });
            onNotify("success", "Grupos eliminados. Já podem ser formados de novo.");
        } catch (err) {
            onNotify("error", err.message);
        }
    }

    return (
        <div className="mx-auto max-w-[1180px]">
            <PageHeader
                title="Grupos formados"
                description="Guarde os grupos de uma UC como resultado final e consulte os alunos e a role de cada um."
            />

            <Card className="mt-6">
                <SelectField label="Unidade curricular" value={selectedUnitId} onChange={(event) => handleSelectUnit(event.target.value)}>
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

            {isLoading && <p className="py-12 text-center text-sm text-muted">A carregar os grupos…</p>}

            {selectedUnit && !isLoading && saved && !hasGroups && (
                <Card className="mt-4 space-y-5">
                    <SectionTitle
                        title="Grupos ainda não guardados"
                        aside={selectedUnit.code}
                        description="Enquanto não forem guardados, os grupos mudam sempre que as preferências, as notas ou os alunos da UC mudam."
                    />
                    <Notice icon={InfoIcon}>
                        Ao guardar, os grupos são formados com os dados atuais e passam a ser o resultado final: os alunos
                        passam a ver o seu grupo e os colegas (nunca as roles).
                    </Notice>
                    <div className="flex justify-end border-t border-line pt-5">
                        <Button variant="primary" onClick={handleSave} disabled={isSaving}>
                            <CheckIcon size={16} strokeWidth={2.4} /> {isSaving ? "A formar os grupos…" : "Formar e guardar grupos"}
                        </Button>
                    </div>
                </Card>
            )}

            {selectedUnit && !isLoading && hasGroups && (
                <>
                    <p className="mt-4 text-sm text-muted">
                        {saved.groups.length} grupo(s) guardado(s) em {formatDateTime(saved.savedAt)}.
                    </p>
                    <div className="mt-3 grid gap-4 lg:grid-cols-2">
                        {saved.groups.map((group) => (
                            <Card key={group.groupNumber} className="space-y-3">
                                <h2 className="flex items-center gap-2.5 text-base font-semibold">
                                    <GroupsIcon size={17} className="text-brand" /> Grupo {group.groupNumber}
                                    <CountPill tone="brand">média {formatGrade(group.gradeAverage)}</CountPill>
                                </h2>
                                <table className="w-full text-sm">
                                    <thead>
                                        <tr className="border-b border-line text-left text-xs text-muted">
                                            <th className="py-2 font-medium">Aluno</th>
                                            <th className="py-2 font-medium">Role</th>
                                            <th className="py-2 text-right font-medium">Média</th>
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
                                                    {member.role ?? <span className="italic text-muted">sem role</span>}
                                                    {member.preferenceRank && (
                                                        <span className="ml-2 text-xs text-muted">({member.preferenceRank}.ª escolha)</span>
                                                    )}
                                                </td>
                                                <td className="py-2 text-right tabular-nums">{formatGrade(member.gradeAverage)}</td>
                                            </tr>
                                        ))}
                                    </tbody>
                                </table>
                            </Card>
                        ))}
                    </div>
                    {canDelete && (
                        <Card className="mt-4 flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
                            <p className="text-xs text-muted">
                                Ação reservada ao administrador: eliminar para formar os grupos de novo.
                            </p>
                            <Button variant="danger" onClick={handleDelete}>
                                Eliminar grupos
                            </Button>
                        </Card>
                    )}
                </>
            )}

            {!selectedUnitId && (
                <p className="mt-5 flex items-center gap-2 text-xs text-muted">
                    <InfoIcon size={14} /> Escolha uma UC para ver ou guardar os seus grupos.
                </p>
            )}
        </div>
    );
}
