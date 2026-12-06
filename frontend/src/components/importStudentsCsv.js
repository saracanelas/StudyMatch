/** Largest file accepted: far more than the list of a class needs. */
export const MAX_FILE_SIZE = 1024 * 1024;

/** Example file offered to the administrator. */
export const CSV_TEMPLATE =
    "numero;nome;email;ano;curso;nascimento\r\n2024001;Ana Costa;ana.costa@studymatch.pt;2024;LEI;2005-03-14\r\n";

const REQUIRED_COLUMNS = ["numero", "nome", "email", "ano", "curso"];
const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;
const TODAY = new Date().toISOString().slice(0, 10);

/** Lower case without accents, so "Número" and "numero" are the same column. */
const normalize = (text) =>
    text
        .normalize("NFD")
        .replace(/[\u0300-\u036f]/g, "")
        .trim()
        .toLowerCase();

/** Returns the reason why the file cannot be used, or "" when it is accepted. */
export function checkFile(file) {
    if (!file.name.toLowerCase().endsWith(".csv")) return "O ficheiro tem de ser .csv.";
    if (file.size === 0) return "O ficheiro está vazio.";
    if (file.size > MAX_FILE_SIZE) return "O ficheiro é demasiado grande (máximo 1 MB).";
    return "";
}

/**
 * Splits CSV text into rows of cells. Handles quoted cells (with ; or line breaks inside, and "" for a quote),
 * a BOM at the start and both ; and , as separator (taken from the first line).
 */
export function parseCsv(text) {
    const content = text.replace(/^\uFEFF/, "");
    const firstLine = content.split(/\r?\n/, 1)[0];
    const separator = firstLine.split(";").length >= firstLine.split(",").length ? ";" : ",";

    const rows = [];
    let row = [];
    let cell = "";
    let inQuotes = false;

    for (let i = 0; i < content.length; i++) {
        const char = content[i];
        if (inQuotes) {
            if (char === '"' && content[i + 1] === '"') {
                cell += '"';
                i++;
            } else if (char === '"') {
                inQuotes = false;
            } else {
                cell += char;
            }
        } else if (char === '"') {
            inQuotes = true;
        } else if (char === separator) {
            row.push(cell);
            cell = "";
        } else if (char === "\n" || char === "\r") {
            if (char === "\r" && content[i + 1] === "\n") i++;
            row.push(cell);
            cell = "";
            rows.push(row);
            row = [];
        } else {
            cell += char;
        }
    }
    if (cell !== "" || row.length > 0) {
        row.push(cell);
        rows.push(row);
    }
    return rows;
}

/**
 * Maps the rows of the file to students and checks each one (the backend checks again when creating).
 * Returns { students, errors, fileError }: `students` are the valid rows in the shape createStudent expects
 * (plus the line of the file), `errors` are { line, message } for the rows that cannot be imported and
 * `fileError` is set when the header is wrong.
 */
export function readStudents(rows, courses) {
    const [headerRow, ...dataRows] = rows;
    const header = (headerRow ?? []).map(normalize);
    const missing = REQUIRED_COLUMNS.filter((column) => !header.includes(column));
    if (missing.length > 0) {
        return { students: [], errors: [], fileError: `Faltam colunas obrigatórias: ${missing.join(", ")}.` };
    }

    const coursesByCode = new Map(courses.map((course) => [course.code.trim().toLowerCase(), course]));
    const seenNumbers = new Set();
    const seenEmails = new Set();
    const students = [];
    const errors = [];

    dataRows.forEach((cells, index) => {
        if (cells.every((cell) => cell.trim() === "")) return; // blank line
        const line = index + 2; // line 1 is the header
        const value = (column) => (cells[header.indexOf(column)] ?? "").trim();

        const number = value("numero");
        const name = value("nome");
        const email = value("email");
        const enrollmentYear = Number(value("ano"));
        const course = coursesByCode.get(value("curso").toLowerCase());
        const birthday = value("nascimento");
        const problems = [];

        if (!number) problems.push("falta o número");
        else if (number.length > 20) problems.push("número com mais de 20 caracteres");
        else if (seenNumbers.has(number)) problems.push("número repetido no ficheiro");

        if (!name) problems.push("falta o nome");
        else if (name.length > 100) problems.push("nome com mais de 100 caracteres");

        if (!EMAIL_PATTERN.test(email) || email.length > 100) problems.push("email inválido");
        else if (seenEmails.has(email.toLowerCase())) problems.push("email repetido no ficheiro");

        if (!Number.isInteger(enrollmentYear) || enrollmentYear < 1950 || enrollmentYear > 2100) {
            problems.push("ano inválido (1950 a 2100)");
        }
        if (!course) problems.push(`o curso "${value("curso")}" não existe`);
        if (birthday && (!/^\d{4}-\d{2}-\d{2}$/.test(birthday) || birthday >= TODAY)) {
            problems.push("data de nascimento inválida (AAAA-MM-DD, no passado)");
        }

        if (problems.length > 0) {
            errors.push({ line, message: problems.join("; ") });
            return;
        }
        seenNumbers.add(number);
        seenEmails.add(email.toLowerCase());
        students.push({ line, number, name, email, birthday, enrollmentYear, courseId: course.id });
    });

    return { students, errors, fileError: "" };
}