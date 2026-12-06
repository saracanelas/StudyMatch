import { useEffect, useState } from "react";
import { getOpenUnitsForStudent, getStudentGroup } from "../api";
import { Card, ErrorBanner, Notice, PageHeader, SectionTitle, SelectField } from "../components/ui";
import { initials } from "../components/format";
import { InfoIcon } from "../components/Icons";

/**
 * Page where a student sees their group in a curricular unit and who their colleagues are.
 * Roles are never shown: the endpoint used does not even send them.
 * `studentNumber` is always the one of the logged-in student.
 */
export default function StudentGroupPage({ studentNumber }) {
    const [isLoadingUnits, setIsLoadingUnits] = useState(true);
    const [units, setUnits] = useState([]);
    const [selectedUnitId, setSelectedUnitId] = useState("");
    const [group, setGroup] = useState(null);
    const [error, setError] = useState("");
    const [info, setInfo] = useState("");

    useEffect(() => {
        let cancelled = false;
        getOpenUnitsForStudent(studentNumber)
            .then((openUnits) => {
                if (!cancelled) setUnits(openUnits);
            })
            .catch((err) => {
                if (!cancelled) setError(err.message);
            })
            .finally(() => {
                if (!cancelled) setIsLoadingUnits(false);
            });
        return () => { cancelled = true; };
    }, [studentNumber]);

    /** Loads the student's group in the chosen unit. */
    async function handleOpenUnit(unitId) {
        setSelectedUnitId(unitId);
        setGroup(null);
        setError("");
        setInfo("");
        if (!unitId) return;
        try {
            setGroup(await getStudentGroup(unitId, studentNumber));
        } catch (err) {
            // "not formed yet" is expected while the teacher has not saved the groups: shown as information
            if (err.message.includes("ainda não foram formados")) {
                setInfo(err.message + ". Volte mais tarde.");
            } else {
                setError(err.message);
            }
        }
    }

    return (
        <div className="mx-auto max-w-[880px]">
            <PageHeader
                title="O meu grupo"
            />

            <div className="mt-4">
                <ErrorBanner message={error} />
            </div>

            {isLoadingUnits && <p className="py-12 text-center text-sm text-muted">A carregar as unidades curriculares…</p>}

            {!isLoadingUnits && (
                <Card className="mt-2 space-y-5">
                    {units.length === 0 ? (
                        <Notice icon={InfoIcon}>Não tem nenhuma unidade curricular com trabalho de grupo.</Notice>
                    ) : (
                        <SelectField label="Unidade curricular" value={selectedUnitId} onChange={(event) => handleOpenUnit(event.target.value)}>
                            <option value="">Escolha uma unidade curricular</option>
                            {units.map((unit) => (
                                <option key={unit.id} value={unit.id}>
                                    {unit.code} · {unit.name}
                                </option>
                            ))}
                        </SelectField>
                    )}

                    {info && <Notice icon={InfoIcon}>{info}</Notice>}

                    {group && (
                        <>
                            <SectionTitle title={`Grupo ${group.groupNumber}`} aside={`${group.members.length} membros`} />
                            <ul className="overflow-hidden rounded-lg border border-line">
                                {group.members.map((member) => (
                                    <li key={member.studentNumber} className="flex items-center gap-3 border-b border-line px-4 py-3 last:border-b-0">
                                        <span className="grid size-8 shrink-0 place-items-center rounded-full bg-brand-soft text-xs font-semibold text-brand">
                                            {initials(member.nameStudent ?? "")}
                                        </span>
                                        <span className="flex-1 text-sm font-medium">
                                            {member.nameStudent ?? "—"}
                                            {member.studentNumber === studentNumber && <span className="ml-2 text-xs text-brand">(eu)</span>}
                                        </span>
                                        <span className="text-xs text-muted">{member.studentNumber}</span>
                                    </li>
                                ))}
                            </ul>
                        </>
                    )}
                </Card>
            )}
        </div>
    );
}