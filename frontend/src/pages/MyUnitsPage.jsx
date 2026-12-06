import { useEffect, useState } from "react";
import { getStudentGrades } from "../api";
import { Card, ErrorBanner, Notice, PageHeader, SectionTitle } from "../components/ui";
import { cx } from "../components/cx";
import { formatGrade } from "../components/format";
import { BookIcon, InfoIcon } from "../components/Icons";

/** Big number with a caption. */
function Metric({ label, value, hint }) {
    return (
        <div className="rounded-lg border border-line bg-page px-3 py-2.5">
            <p className="text-[11px] text-muted">{label}</p>
            <p className="mt-0.5 text-lg font-semibold">{value}</p>
            {hint && <p className="mt-0.5 text-[11px] text-muted">{hint}</p>}
        </div>
    );
}

/**
 * "Minhas UCs": the units the student is enrolled in and their grades (read only).
 * `studentNumber` is always the one of the logged-in student.
 */
export default function MyUnitsPage({ studentNumber }) {
    const [data, setData] = useState(null);
    const [error, setError] = useState("");

    useEffect(() => {
        let cancelled = false;
        getStudentGrades(studentNumber)
            .then((result) => { if (!cancelled) setData(result); })
            .catch((err) => { if (!cancelled) setError(err.message); });
        return () => { cancelled = true; };
    }, [studentNumber]);

    const units = data?.units ?? [];
    const graded = units.filter((unit) => unit.grade !== null && unit.grade !== undefined);

    return (
        <div className="mx-auto max-w-[880px]">
            <PageHeader
                title="Minhas UCs"
                description="As unidades curriculares em que estás inscrito e as tuas notas."
            />
            <ErrorBanner message={error} />

            {!data && !error && <p className="py-12 text-center text-sm text-muted">A carregar as tuas UCs…</p>}

            {data && (
                <Card className="mt-6 space-y-5">
                    <div className="grid grid-cols-3 gap-2.5">
                        <Metric label="UCs inscritas" value={units.length} />
                        <Metric label="Com nota" value={graded.length} hint={`${units.length - graded.length} por avaliar`} />
                        <Metric label="Média (ponderada por ECTS)" value={formatGrade(data.gradeAverage)} />
                    </div>

                    <SectionTitle
                        title="UCs e notas"
                        aside="Só leitura"
                        description="Se fizeste uma UC em mais de um ano letivo, conta a melhor nota, e é essa que aparece aqui."
                    />

                    {units.length === 0 ? (
                        <Notice icon={InfoIcon}>Ainda não estás inscrito em nenhuma UC.</Notice>
                    ) : (
                        <ul className="overflow-hidden rounded-lg border border-line">
                            {units.map((unit) => {
                                const hasGrade = unit.grade !== null && unit.grade !== undefined;
                                return (
                                    <li key={unit.idUnit} className="flex items-center gap-3 border-b border-line px-4 py-3 last:border-b-0">
                                        <span className="grid size-8 shrink-0 place-items-center rounded-md bg-page text-muted">
                                            <BookIcon size={16} />
                                        </span>
                                        <div className="min-w-0 flex-1">
                                            <p className="truncate text-[13px] font-medium">{unit.nameUnit}</p>
                                            <p className="mt-0.5 text-[11px] text-muted">
                                                {unit.codeUnit} · {unit.ects} ECTS
                                                {unit.academicYear && ` · ${unit.academicYear}`}
                                            </p>
                                        </div>
                                        <span
                                            title={hasGrade ? "A tua nota" : "Ainda sem nota"}
                                            className={cx(
                                                "grid h-9 min-w-[4.5rem] place-items-center rounded-lg border border-line bg-page px-2 text-sm font-semibold",
                                                hasGrade ? (unit.grade >= 9.5 ? "text-mint-ink" : "text-red-700") : "text-muted"
                                            )}
                                        >
                                            {formatGrade(unit.grade)}
                                        </span>
                                    </li>
                                );
                            })}
                        </ul>
                    )}
                </Card>
            )}
        </div>
    );
}