import { useState } from "react";
import { importStudents } from "../api";
import { Button, Card, ErrorBanner, Field, FormPage, Notice, SectionTitle } from "../components/ui";
import { PlusIcon } from "../components/Icons";
import { CSV_TEMPLATE, checkFile, decodeCsv, parseCsv, readStudents } from "../components/importStudentsCsv";
import { downloadCsv } from "../components/exportCsv";

/**
 * "Importar estudantes" page: reads a CSV file, shows what is wrong with it and, when every line is valid,
 * creates all the students in one request. It is all or nothing: while there are invalid lines the import is
 * not allowed, and if the server refuses a line no student is created. `onFinished(created)` is called when the
 * page closes after an import, so the lists are reloaded.
 */
export default function StudentImportPage({ courses, onCancel, onFinished }) {
    const [fileName, setFileName] = useState("");
    const [parsed, setParsed] = useState(null);
    const [password, setPassword] = useState("");
    const [errorMessage, setErrorMessage] = useState("");
    const [serverErrors, setServerErrors] = useState([]);
    const [isImporting, setIsImporting] = useState(false);
    const [createdCount, setCreatedCount] = useState(null);

    const hasCourses = courses.length > 0;
    const hasLineErrors = Boolean(parsed) && parsed.errors.length > 0;
    const isReady = Boolean(parsed) && !parsed.fileError && !hasLineErrors && parsed.students.length > 0;
    const canImport = isReady && !isImporting && createdCount === null;

    /** Checks and reads the chosen file; a new file clears the result of the previous one. */
    async function handleFile(event) {
        const file = event.target.files[0];
        setParsed(null);
        setCreatedCount(null);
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
            setParsed(readStudents(rows, courses));
        } catch {
            setErrorMessage("Não foi possível ler o ficheiro.");
        }
    }

    /** Sends the whole file in one request; the server creates every student or none. */
    async function handleSubmit(event) {
        event.preventDefault();
        if (!canImport) return;
        setIsImporting(true);
        setErrorMessage("");
        setServerErrors([]);
        try {
            setCreatedCount(await importStudents(parsed.students, password));
        } catch (error) {
            setErrorMessage(error.message);
            setServerErrors(error.lineErrors ?? []);
        } finally {
            setIsImporting(false);
        }
    }

    /** Closes the page; after an import the lists must be reloaded. Not allowed while the import is running. */
    function close() {
        if (isImporting) return;
        if (createdCount !== null) onFinished(createdCount);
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
            footerNote={
                isImporting
                    ? "A importar… não feche a página até terminar."
                    : "Se alguma linha for inválida, nenhum estudante é criado."
            }
            actions={
                <>
                    <Button size="lg" onClick={close} disabled={isImporting}>
                        {createdCount !== null ? "Concluir" : "Cancelar"}
                    </Button>
                    {createdCount === null && (
                        <Button size="lg" variant="primary" type="submit" disabled={!canImport}>
                            <PlusIcon size={18} />
                            {isImporting ? "A importar…" : `Importar ${parsed?.students.length ?? 0} estudante(s)`}
                        </Button>
                    )}
                </>
            }
        >
            <ErrorBanner message={errorMessage} />

            {serverErrors.length > 0 && (
                <Card>
                    <ul className="space-y-1 text-sm text-red-700">
                        {serverErrors.map((error) => (
                            <li key={error.line}>
                                Linha {error.line}: {error.message}
                            </li>
                        ))}
                    </ul>
                </Card>
            )}

            {!hasCourses && (
                <Notice tone="rose">
                    Ainda não existe nenhum curso. Crie primeiro um curso em “Cursos e UCs” para poder importar estudantes.
                </Notice>
            )}

            <section className="space-y-5">
                <SectionTitle title="Ficheiro" />
                <Notice>
                    Ficheiro .csv (máximo 1 MB e 500 estudantes), com cabeçalho e separado por “;”. Colunas obrigatórias:{" "}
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
                    disabled={!hasCourses || isImporting || createdCount !== null}
                    aria-label="Ficheiro CSV de estudantes"
                    className="block w-full text-sm"
                />
                {fileName && <p className="text-sm text-muted">Ficheiro: {fileName}</p>}
            </section>

            {parsed?.fileError && <ErrorBanner message={parsed.fileError} />}

            {parsed && !parsed.fileError && (
                <section className="space-y-5">
                    <SectionTitle title="Pré-visualização" />
                    {hasLineErrors ? (
                        <>
                            <Notice tone="rose">
                                {parsed.errors.length} linha(s) com erro. Corrija o ficheiro e volte a carregá-lo: enquanto
                                houver linhas com erro, nenhum estudante é criado.
                            </Notice>
                            <Card>
                                <ul className="space-y-1 text-sm text-red-700">
                                    {parsed.errors.map((error) => (
                                        <li key={error.line}>
                                            Linha {error.line}: {error.message}
                                        </li>
                                    ))}
                                </ul>
                            </Card>
                        </>
                    ) : (
                        <p className="text-sm">
                            <strong>{parsed.students.length}</strong> linha(s) válida(s), prontas a importar.
                        </p>
                    )}
                </section>
            )}

            {isReady && createdCount === null && (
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

            {createdCount !== null && (
                <Notice>
                    <strong>{createdCount}</strong> estudante(s) criado(s).
                </Notice>
            )}
        </FormPage>
    );
}