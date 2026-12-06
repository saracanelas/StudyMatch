import { useRef, useState } from "react";
import { getEnrollmentsOfUnit, importGrades, setEnrollmentGrade } from "../api";
import GradeInput from "../components/GradeInput";
import { Button, Card, CountPill, ErrorBanner, Notice, PageHeader, SectionTitle, SelectField } from "../components/ui";
import { formatGrade, initials } from "../components/format";
import { InfoIcon } from "../components/Icons";
import { academicYearOf } from "../components/assignments";
import { downloadCsv } from "../components/exportCsv";
import { checkFile, decodeCsv, parseCsv } from "../components/importStudentsCsv";
import { MAX_GRADES, gradesTemplate, readGrades } from "../components/importGradesCsv";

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

/** List of the lines of a file that cannot be imported. */
function LineErrors({ errors }) {
    return (
        <ul className="space-y-1 rounded-lg border border-line px-4 py-3 text-sm text-red-700">
            {errors.map((error) => (
                <li key={error.line}>
                    Linha {error.line}: {error.message}
                </li>
            ))}
        </ul>
    );
}

/**
 * Grades of a CSV file for the students enrolled in the unit this academic year. It is all or nothing: while the
 * file has invalid lines it cannot be imported, and if the server refuses a line no grade changes.
 * `onImported(count)` is called after an import, so the list is reloaded.
 */
function GradesImport({ unit, enrollments, academicYear, onImported, onNotify }) {
    const [fileName, setFileName] = useState("");
    const [parsed, setParsed] = useState(null);
    const [errorMessage, setErrorMessage] = useState("");
    const [serverErrors, setServerErrors] = useState([]);
    const [isImporting, setIsImporting] = useState(false);
    const [inputKey, setInputKey] = useState(0);

    const hasLineErrors = Boolean(parsed) && parsed.errors.length > 0;
    const canImport = Boolean(parsed) && !parsed.fileError && !hasLineErrors && parsed.grades.length > 0 && !isImporting;
    const replaced = parsed ? parsed.grades.filter((grade) => grade.previousGrade !== null).length : 0;

    /** Clears the chosen file and its result. */
    function reset() {
        setParsed(null);
        setFileName("");
        setServerErrors([]);
        setErrorMessage("");
        setInputKey((key) => key + 1);
    }

    async function handleFile(event) {
        const file = event.target.files[0];
        setParsed(null);
        setServerErrors([]);
        setErrorMessage("");
        setFileName("");
        if (!file) return;

        const problem = checkFile(file);
        if (problem) {
            setErrorMessage(problem);
            event.target.value = "";
            return;
        }
        try {
            const rows = parseCsv(decodeCsv(await file.arrayBuffer()));
            setFileName(file.name);
            setParsed(readGrades(rows, enrollments, academicYear));
        } catch {
            setErrorMessage("Não foi possível ler o ficheiro.");
        }
    }

    async function handleImport() {
        if (!canImport) return;
        setIsImporting(true);
        setErrorMessage("");
        setServerErrors([]);
        try {
            const imported = await importGrades(unit.id, parsed.grades);
            reset();
            onNotify("success", `${imported} nota(s) registada(s). As médias dos estudantes foram atualizadas.`);
            onImported(imported);
        } catch (error) {
            setErrorMessage(error.message);
            setServerErrors(error.lineErrors ?? []);
        } finally {
            setIsImporting(false);
        }
    }

    return (
        <Card className="mt-4 space-y-4">
            <SectionTitle
                title="Importar notas (CSV)"
                aside={`${unit.code} · ${academicYear}`}
                description="Lance as notas de vários alunos de uma vez. Se alguma linha tiver erro, nenhuma nota é registada."
            />
            <Notice>
                Ficheiro .csv (máximo 1 MB e {MAX_GRADES} linhas), com cabeçalho e separado por “;”. Colunas obrigatórias:{" "}
                <strong>numero</strong> e <strong>nota</strong> (0 a 20, por exemplo 15,5). As outras colunas são ignoradas.
                Uma nota que o aluno já tenha neste ano letivo é substituída.{" "}
                <button
                    type="button"
                    onClick={() => downloadCsv(`notas-${unit.code}-${academicYear.replace("/", "-")}.csv`, gradesTemplate(enrollments))}
                    className="font-semibold text-brand underline"
                >
                    Descarregar ficheiro com os alunos inscritos
                </button>
            </Notice>
            <input
                key={inputKey}
                type="file"
                accept=".csv,text/csv"
                onChange={handleFile}
                disabled={isImporting}
                aria-label="Ficheiro CSV de notas"
                className="block w-full text-sm"
            />

            <ErrorBanner message={errorMessage} />
            {serverErrors.length > 0 && <LineErrors errors={serverErrors} />}
            {parsed?.fileError && <ErrorBanner message={parsed.fileError} />}

            {parsed && !parsed.fileError && (
                <>
                    {hasLineErrors ? (
                        <>
                            <Notice tone="rose">
                                {fileName}: {parsed.errors.length} linha(s) com erro. Corrija o ficheiro e volte a carregá-lo:
                                enquanto houver linhas com erro, nenhuma nota é registada.
                            </Notice>
                            <LineErrors errors={parsed.errors} />
                        </>
                    ) : parsed.grades.length === 0 ? (
                        <Notice tone="rose">{fileName}: o ficheiro não tem notas.</Notice>
                    ) : (
                        <p className="text-sm">
                            {fileName}: <strong>{parsed.grades.length}</strong> nota(s) prontas a registar
                            {replaced > 0 && `, das quais ${replaced} substitui(em) uma nota que já existia`}.
                        </p>
                    )}
                    <div className="flex flex-wrap gap-2">
                        <Button variant="primary" onClick={handleImport} disabled={!canImport}>
                            {isImporting ? "A importar…" : `Registar ${parsed.grades.length} nota(s)`}
                        </Button>
                        <Button onClick={reset} disabled={isImporting}>
                            Cancelar
                        </Button>
                    </div>
                </>
            )}
        </Card>
    );
}

/**
 * Teacher page: the students enrolled in the units the teacher teaches, with their grades, by academic year.
 * A student who took the unit in more than one year has one enrollment per year; the best grade is the one that
 * counts for their average. The grades of the current year can also be imported from a CSV file.
 * `units` are the units of the logged-in teacher.
 */
export default function TeacherGradesPage({ units, onNotify }) {
    const currentYear = academicYearOf();
    const [selectedUnitId, setSelectedUnitId] = useState("");
    const [selectedYear, setSelectedYear] = useState(currentYear);
    const [enrollments, setEnrollments] = useState([]);
    const [isLoading, setIsLoading] = useState(false);
    const latestRequest = useRef(0);

    const selectedUnit = units.find((unit) => String(unit.id) === String(selectedUnitId));
    // The years with enrollments, newest first; the current year is always offered
    const years = [...new Set([currentYear, ...enrollments.map((enrollment) => enrollment.academicYear)])]
        .sort()
        .reverse();
    const ofYear = enrollments.filter((enrollment) => enrollment.academicYear === selectedYear);
    const sorted = [...ofYear].sort((a, b) => (a.student?.name ?? "").localeCompare(b.student?.name ?? "", "pt"));
    const unitAverage = mean(ofYear.map((enrollment) => enrollment.grade));
    const passed = ofYear.filter((enrollment) => enrollment.grade !== null && enrollment.grade >= 9.5).length;

    /** Loads the enrollments of a unit (every year); only the answer to the latest request is kept. */
    async function loadEnrollments(unitId) {
        const requestId = ++latestRequest.current;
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

    async function handleSelectUnit(unitId) {
        setSelectedUnitId(unitId);
        setSelectedYear(currentYear);
        setEnrollments([]);
        if (!unitId) {
            latestRequest.current++;
            setIsLoading(false);
            return;
        }
        await loadEnrollments(unitId);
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

            <Card className="mt-6 grid gap-4 sm:grid-cols-[1fr_180px]">
                <SelectField label="Unidade curricular" value={selectedUnitId} onChange={(event) => handleSelectUnit(event.target.value)}>
                    <option value="">Escolha uma unidade curricular</option>
                    {units.map((unit) => (
                        <option key={unit.id} value={unit.id}>
                            {unit.code} · {unit.name}
                        </option>
                    ))}
                </SelectField>
                <SelectField
                    label="Ano letivo"
                    value={selectedYear}
                    disabled={!selectedUnit}
                    onChange={(event) => setSelectedYear(event.target.value)}
                >
                    {years.map((year) => (
                        <option key={year} value={year}>
                            {year}
                            {year === currentYear ? " (atual)" : ""}
                        </option>
                    ))}
                </SelectField>
            </Card>

            {selectedUnit && (
                <Card className="mt-4 space-y-5">
                    <SectionTitle
                        title={
                            <span className="flex items-center gap-2.5">
                                Alunos inscritos <CountPill tone="sky">{isLoading ? "…" : ofYear.length}</CountPill>
                            </span>
                        }
                        aside={`${selectedUnit.code} · ${selectedYear}`}
                        description="Um aluno que repete a UC tem uma inscrição por ano letivo; para a média conta a melhor nota."
                    />

                    <div className="grid grid-cols-3 gap-2.5">
                        <Metric label="Inscritos" value={isLoading ? "…" : ofYear.length} />
                        <Metric label="Média da UC" value={isLoading ? "…" : formatGrade(unitAverage === null ? null : Math.round(unitAverage * 100) / 100)} />
                        <Metric label="Aprovados (≥ 9,5)" value={isLoading ? "…" : passed} />
                    </div>

                    {isLoading ? (
                        <p className="py-8 text-center text-sm text-muted">A carregar alunos…</p>
                    ) : sorted.length === 0 ? (
                        <p className="rounded-lg border border-dashed border-line py-8 text-center text-sm text-muted">
                            Não há alunos inscritos nesta UC em {selectedYear}.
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

            {selectedUnit && !isLoading && selectedYear === currentYear && ofYear.length > 0 && (
                <GradesImport
                    key={selectedUnit.id}
                    unit={selectedUnit}
                    enrollments={ofYear}
                    academicYear={currentYear}
                    onNotify={onNotify}
                    onImported={() => loadEnrollments(selectedUnit.id)}
                />
            )}

            {!selectedUnitId && (
                <p className="mt-5 flex items-center gap-2 text-xs text-muted">
                    <InfoIcon size={14} /> Escolha uma das suas UCs para ver os alunos inscritos e as notas.
                </p>
            )}
        </div>
    );
}
