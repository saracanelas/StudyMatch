import { useRef, useState } from "react";
import { getEnrollmentsOfUnit, setEnrollmentGrade } from "../api";
import GradeInput from "../components/GradeInput";
import { Card, CountPill, PageHeader, SectionTitle, SelectField } from "../components/ui";
import { formatGrade, initials } from "../components/format";
import { InfoIcon } from "../components/Icons";

/** Simple mean of the grades that are not null, or null if there are none. */
function mean(values) {
    const present = values.filter((value) => value !== null && value !== undefined);
    return present.length ? present.reduce((sum, value) => sum + value, 0) / present.length : null;
}

/** Big number with a caption. */
function Metric({ label, value }) {
    return (
        <div className="rounded-lg border border-line bg-page px-3 py-2.5">
            <p className="text-[11px] text-muted">{label}</p>
            <p className="mt-0.5 text-lg font-semibold">{value}</p>
        </div>
    );
}

/**
 * Teacher page: the students enrolled in the units the teacher teaches, with their grades.
 * `units` are the units of the logged-in teacher.
 */
export default function TeacherGradesPage({ units, onNotify }) {
    const [selectedUnitId, setSelectedUnitId] = useState("");
    const [enrollments, setEnrollments] = useState([]);
    const [isLoading, setIsLoading] = useState(false);
    const latestRequest = useRef(0);

    const selectedUnit = units.find((unit) => String(unit.id) === String(selectedUnitId));
    const sorted = [...enrollments].sort((a, b) => (a.student?.name ?? "").localeCompare(b.student?.name ?? "", "pt"));
    const unitAverage = mean(enrollments.map((enrollment) => enrollment.grade));
    const passed = enrollments.filter((enrollment) => enrollment.grade !== null && enrollment.grade >= 9.5).length;

    async function handleSelectUnit(unitId) {
        const requestId = ++latestRequest.current;
        setSelectedUnitId(unitId);
        setEnrollments([]);
        if (!unitId) {
            setIsLoading(false);
            return;
        }
        setIsLoading(true);
        try {
            const loaded = await getEnrollmentsOfUnit(unitId);
            if (requestId === latestRequest.current) setEnrollments(loaded);
        } catch (error) {
            if (requestId === latestRequest.current) onNotify("error", error.message);
        } finally {
            if (requestId === latestRequest.current) setIsLoading(false);
        }
    }

    async function handleSaveGrade(enrollment, grade) {
        try {
            const saved = await setEnrollmentGrade(enrollment.id, grade);
            setEnrollments((current) =>
                current.map((item) => (item.id === enrollment.id ? { ...item, grade: saved.grade } : item))
            );
            onNotify("success", grade === null ? "Nota removida." : "Nota guardada. A média do estudante foi atualizada.");
        } catch (error) {
            onNotify("error", error.message);
        }
    }

    return (
        <div className="mx-auto max-w-[880px]">
            <PageHeader
                title="Alunos e notas"
                description="Consulte os alunos inscritos nas UCs que leciona e lance ou altere as respetivas notas."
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

            {selectedUnit && (
                <Card className="mt-4 space-y-5">
                    <SectionTitle
                        title={
                            <span className="flex items-center gap-2.5">
                                Alunos inscritos <CountPill tone="sky">{isLoading ? "…" : enrollments.length}</CountPill>
                            </span>
                        }
                        aside={`${selectedUnit.code} · ${selectedUnit.name}`}
                    />

                    <div className="grid grid-cols-3 gap-2.5">
                        <Metric label="Inscritos" value={isLoading ? "…" : enrollments.length} />
                        <Metric label="Média da UC" value={isLoading ? "…" : formatGrade(unitAverage === null ? null : Math.round(unitAverage * 100) / 100)} />
                        <Metric label="Aprovados (≥ 9,5)" value={isLoading ? "…" : passed} />
                    </div>

                    {isLoading ? (
                        <p className="py-8 text-center text-sm text-muted">A carregar alunos…</p>
                    ) : sorted.length === 0 ? (
                        <p className="rounded-lg border border-dashed border-line py-8 text-center text-sm text-muted">
                            Ainda não há alunos inscritos nesta UC.
                        </p>
                    ) : (
                        <div>
                            <p className="mb-2 text-right text-[11px] text-muted">Nota de 0 a 20 · Enter para guardar · vazio para apagar</p>
                            <ul className="overflow-hidden rounded-lg border border-line">
                                {sorted.map((enrollment) => (
                                    <li key={enrollment.id} className="flex items-center gap-3 border-b border-line px-4 py-3 last:border-b-0">
                                        <span className="grid size-8 shrink-0 place-items-center rounded-full bg-rose text-[11px] font-semibold text-rose-ink">
                                            {initials(enrollment.student?.name ?? "#")}
                                        </span>
                                        <div className="min-w-0 flex-1">
                                            <p className="truncate text-[13px] font-medium">{enrollment.student?.name}</p>
                                            <p className="mt-0.5 text-[11px] text-muted">Nº {enrollment.student?.number}</p>
                                        </div>
                                        <GradeInput
                                            grade={enrollment.grade}
                                            label={`nota de ${enrollment.student?.name}`}
                                            onSave={(grade) => handleSaveGrade(enrollment, grade)}
                                        />
                                    </li>
                                ))}
                            </ul>
                        </div>
                    )}
                </Card>
            )}

            {!selectedUnitId && (
                <p className="mt-5 flex items-center gap-2 text-xs text-muted">
                    <InfoIcon size={14} /> Escolha uma das suas UCs para ver os alunos inscritos e as notas.
                </p>
            )}
        </div>
    );
}