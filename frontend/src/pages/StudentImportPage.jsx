import { useState } from "react";
import { createStudent } from "../api";
import { Button, Card, ErrorBanner, Field, FormPage, Notice, SectionTitle } from "../components/ui";
import { PlusIcon } from "../components/Icons";
import { CSV_TEMPLATE, checkFile, decodeCsv, parseCsv, readStudents } from "../components/importStudentsCsv";
import { downloadCsv } from "../components/exportCsv";

/**
 * "Importar estudantes" page: reads a CSV file, shows what can and cannot be imported and creates the students
 * one by one with the same createStudent used by the form. `onFinished(created)` is called when the page closes
 * after an import, so the lists are reloaded.
 */
export default function StudentImportPage({ courses, onCancel, onFinished }) {
    const [fileName, setFileName] = useState("");
    const [parsed, setParsed] = useState(null);
    const [password, setPassword] = useState("");
    const [errorMessage, setErrorMessage] = useState("");
    const [isImporting, setIsImporting] = useState(false);
    const [progress, setProgress] = useState(0);
    const [result, setResult] = useState(null);

    const hasCourses = courses.length > 0;
    const canImport = parsed && parsed.students.length > 0 && !isImporting && !result;

    /** Checks and reads the chosen file. */
    async function handleFile(event) {
        const file = event.target.files[0];
        setParsed(null);
        setResult(null);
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
            setParsed(readStudents(rows, courses));
        } catch {
            setErrorMessage("Não foi possível ler o ficheiro.");
        }
    }

    /** Creates the valid students one by one; the ones the backend refuses are listed at the end. */
    async function handleSubmit(event) {
        event.preventDefault();
        if (!canImport) return;
        setIsImporting(true);
        setErrorMessage("");
        setProgress(0);

        let created = 0;
        const failed = [];
        for (const student of parsed.students) {
            try {
                await createStudent({ ...student, password });
                created++;
            } catch (error) {
                failed.push({ line: student.line, message: error.message });
            }
            setProgress(created + failed.length);
        }
        setIsImporting(false);
        setResult({ created, failed });
    }

      /** Closes the page; after an import the lists must be reloaded. Not allowed while students are being created. */
    function close() {
        if (isImporting) return;
        if (result) onFinished(result.created);
        else onCancel();
    }

    return (
        <FormPage
            breadcrumb={["Estudantes", "Importar estudantes"]}
            title="Importar estudantes"
            description="Crie vários estudantes de uma vez a partir de um ficheiro CSV."
            showRequiredHint
            onClose={close}
            onSubmit={handleSubmit}
            footerNote="Os estudantes válidos são criados um a um; os que forem recusados aparecem no resumo."
            actions={
                <>
                    <Button size="lg" onClick={close} disabled={isImporting}>
                        {result ? "Concluir" : "Cancelar"}
                    </Button>
                    {!result && (
                        <Button size="lg" variant="primary" type="submit" disabled={!canImport}>
                            <PlusIcon size={18} />
                            {isImporting
                                ? `A importar… ${progress}/${parsed.students.length}`
                                : `Importar ${parsed?.students.length ?? 0} estudante(s)`}
                        </Button>
                    )}
                </>
            }
        >
            <ErrorBanner message={errorMessage} />

            {!hasCourses && (
                <Notice tone="rose">
                    Ainda não existe nenhum curso. Crie primeiro um curso em “Cursos e UCs” para poder importar estudantes.
                </Notice>
            )}

            <section className="space-y-5">
                <SectionTitle title="Ficheiro" />
                <Notice>
                    Ficheiro .csv (máximo 1 MB), com cabeçalho e separado por “;”. Colunas obrigatórias:{" "}
                    <strong>numero, nome, email, ano, curso</strong> (código do curso). Opcional:{" "}
                    <strong>nascimento</strong> (DD/MM/AAAA ou AAAA-MM-DD).{" "}
                    <button
                        type="button"
                        onClick={() => downloadCsv("estudantes-exemplo.csv", CSV_TEMPLATE)}
                        className="font-semibold text-brand underline"
                    >
                        Descarregar ficheiro de exemplo
                    </button>
                </Notice>
                <input
                    type="file"
                    accept=".csv,text/csv"
                    onChange={handleFile}
                    disabled={!hasCourses || isImporting || Boolean(result)}
                    aria-label="Ficheiro CSV de estudantes"
                    className="block w-full text-sm"
                />
                {fileName && <p className="text-sm text-muted">Ficheiro: {fileName}</p>}
            </section>

            {parsed?.fileError && <ErrorBanner message={parsed.fileError} />}

            {parsed && !parsed.fileError && (
                <section className="space-y-5">
                    <SectionTitle title="Pré-visualização" />
                    <p className="text-sm">
                        <strong>{parsed.students.length}</strong> linha(s) válida(s) e{" "}
                        <strong>{parsed.errors.length}</strong> com erro (essas não serão importadas).
                    </p>
                    {parsed.errors.length > 0 && (
                        <Card>
                            <ul className="space-y-1 text-sm text-red-700">
                                {parsed.errors.map((error) => (
                                    <li key={error.line}>
                                        Linha {error.line}: {error.message}
                                    </li>
                                ))}
                            </ul>
                        </Card>
                    )}
                </section>
            )}

            {parsed && !parsed.fileError && parsed.students.length > 0 && (
                <section className="space-y-5">
                    <SectionTitle title="Acesso à plataforma" />
                    <Field
                        label="Palavra-passe inicial"
                        type="password"
                        required
                        minLength={8}
                        maxLength={72}
                        autoComplete="new-password"
                        placeholder="Mínimo de 8 caracteres"
                        value={password}
                        onChange={(event) => setPassword(event.target.value)}
                        hint="Aplica-se a todos os estudantes importados, que iniciam sessão com o email e esta palavra-passe."
                    />
                </section>
            )}

            {result && (
                <section className="space-y-5">
                    <SectionTitle title="Resumo" />
                    <Notice>
                        <strong>{result.created}</strong> estudante(s) criado(s)
                        {result.failed.length > 0 && <>, <strong>{result.failed.length}</strong> recusado(s) pelo servidor</>}.
                    </Notice>
                    {result.failed.length > 0 && (
                        <Card>
                            <ul className="space-y-1 text-sm text-red-700">
                                {result.failed.map((failure) => (
                                    <li key={failure.line}>
                                        Linha {failure.line}: {failure.message}
                                    </li>
                                ))}
                            </ul>
                        </Card>
                    )}
                </section>
            )}
        </FormPage>
    );
}