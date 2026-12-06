/** Largest file accepted: far more than the list of a class needs. */
export const MAX_FILE_SIZE = 1024 * 1024;

/** Example file offered to the administrator. */
export const CSV_TEMPLATE =
    "numero;nome;email;ano;curso;nascimento\r\n2024001;Ana Costa;ana.costa@studymatch.pt;2024;LEI;2005-03-14\r\n";

const REQUIRED_COLUMNS = ["numero", "nome", "email", "ano", "curso"];
const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

/** Largest number of students in one file; the server refuses more. */
export const MAX_STUDENTS = 500;

/** Today as AAAA-MM-DD in the local time zone, worked out when it is called and not when the module loads. */
function today() {
    const now = new Date();
    return `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, "0")}-${String(now.getDate()).padStart(2, "0")}`;
}

/**
 * Converts a date written as DD/MM/AAAA (the way Excel in Portugal saves it, with or without leading zeros) or
 * as AAAA-MM-DD to AAAA-MM-DD. Returns null when the text is not a real date.
 */
function toIsoDate(text) {
    const iso = /^(\d{4})-(\d{1,2})-(\d{1,2})$/.exec(text);
    const portuguese = /^(\d{1,2})\/(\d{1,2})\/(\d{4})$/.exec(text);
    if (!iso && !portuguese) return null;

    const [year, month, day] = (iso ? [iso[1], iso[2], iso[3]] : [portuguese[3], portuguese[2], portuguese[1]]).map(Number);
    // Date rolls impossible days over (31/02 becomes March), so the date is real only if it comes back the same
    const date = new Date(Date.UTC(year, month - 1, day));
    if (date.getUTCFullYear() !== year || date.getUTCMonth() !== month - 1 || date.getUTCDate() !== day) return null;

    return `${year}-${String(month).padStart(2, "0")}-${String(day).padStart(2, "0")}`;
}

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
 * Decodes the bytes of the file as text. Excel in Portugal saves "CSV (separado por vírgulas)" in Windows-1252,
 * not in UTF-8, and read as UTF-8 "João" would become "Jo�o"; so when the bytes are not valid UTF-8 the file
 * is read as Windows-1252.
 */
export function decodeCsv(buffer) {
    try {
        return new TextDecoder("utf-8", { fatal: true }).decode(buffer);
    } catch {
        return new TextDecoder("windows-1252").decode(buffer);
    }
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
    // Blank lines are skipped below, so they do not count for the limit
    if (dataRows.filter((cells) => cells.some((cell) => cell.trim() !== "")).length > MAX_STUDENTS) {
        return { students: [], errors: [], fileError: `O ficheiro tem mais de ${MAX_STUDENTS} linhas.` };
    }
    const todayText = today();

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
        const birthdayText = value("nascimento");
        const birthday = birthdayText ? toIsoDate(birthdayText) : "";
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
        if (birthdayText && (birthday === null || birthday >= todayText)) {
            problems.push("data de nascimento inválida (DD/MM/AAAA ou AAAA-MM-DD, no passado)");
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