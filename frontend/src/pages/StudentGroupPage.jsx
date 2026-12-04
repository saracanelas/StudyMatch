import { useEffect, useState } from "react";
import { getOpenUnitsForStudent, getStudentGroup } from "../api";
import { Button, Card, ErrorBanner, Notice, PageHeader, SectionTitle, SelectField } from "../components/ui";
import { initials } from "../components/format";
import { InfoIcon } from "../components/Icons";

const STUDENT_NUMBER_PATTERN = /^[A-Za-z0-9]{1,20}$/;

/**
 * Page where a student sees their group in a curricular unit and who their colleagues are.
 * Roles are never shown: the endpoint used does not even send them.
 * Temporary: lives in the admin area until students have their own login, so the student number is typed in.
 */
export default function StudentGroupPage({ studentNumber: loggedInNumber }) {
    const [studentNumber, setStudentNumber] = useState("");
    const [activeStudent, setActiveStudent] = useState(null); // number confirmed with "Entrar"
    const [isLoadingUnits, setIsLoadingUnits] = useState(Boolean(loggedInNumber));
    const [units, setUnits] = useState([]);
    const [selectedUnitId, setSelectedUnitId] = useState("");
    const [group, setGroup] = useState(null);
    const [error, setError] = useState("");
    const [info, setInfo] = useState("");

    const currentStudent = loggedInNumber ?? activeStudent;

    useEffect(() => {
        if (!loggedInNumber) return undefined;
        let cancelled = false;
        getOpenUnitsForStudent(loggedInNumber)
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
    }, [loggedInNumber]);

    /** Loads the units of the typed student number. */
    async function handleEnter(event) {
        event.preventDefault();
        setError("");
        setInfo("");
        setGroup(null);
        setSelectedUnitId("");
        const number = studentNumber.trim();
        if (!STUDENT_NUMBER_PATTERN.test(number)) {
            setError("O número de aluno só pode ter letras e números (máximo 20)");
            return;
        }
        try {
            setUnits(await getOpenUnitsForStudent(number));
            setActiveStudent(number);
        } catch (err) {
            setActiveStudent(null);
            setError(err.message);
        }
    }

    /** Loads the student's group in the chosen unit. */
    async function handleOpenUnit(unitId) {
        setSelectedUnitId(unitId);
        setGroup(null);
        setError("");
        setInfo("");
        if (!unitId) return;
        try {
            setGroup(await getStudentGroup(unitId, currentStudent));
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
                description="Página temporária: simula a área do aluno até os alunos terem conta própria."
            />

            {!loggedInNumber && (
                <Card className="mt-6">
                    <form onSubmit={handleEnter} className="flex flex-col gap-3 sm:flex-row sm:items-end">
                        <label className="block flex-1">
                            <span className="mb-2 block text-sm font-medium">Número de aluno</span>
                            <input
                                value={studentNumber}
                                maxLength={20}
                                placeholder="Ex.: 2024001"
                                onChange={(event) => {
                                    setStudentNumber(event.target.value);
                                    setActiveStudent(null);
                                    setGroup(null);
                                }}
                                className="h-12 w-full rounded-lg border border-line bg-field px-3.5 text-[15px] outline-none transition focus:border-brand focus:ring-3 focus:ring-brand/15"
                            />
                        </label>
                        <Button type="submit" variant="primary" size="lg">
                            Entrar
                        </Button>
                    </form>
                </Card>
            )}

            <div className="mt-4">
                <ErrorBanner message={error} />
            </div>

            {isLoadingUnits && <p className="py-12 text-center text-sm text-muted">A carregar as unidades curriculares…</p>}

            {currentStudent && !isLoadingUnits && (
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
                                            {member.studentNumber === currentStudent && <span className="ml-2 text-xs text-brand">(eu)</span>}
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