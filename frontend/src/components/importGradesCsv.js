/** Largest number of grades in one file; the server refuses more. */
export const MAX_GRADES = 500;

const REQUIRED_COLUMNS = ["numero", "nota"];
// 0 to 20 with up to two decimals, written with a comma (Excel in Portugal) or a point
const GRADE_PATTERN = /^\d{1,2}([.,]\d{1,2})?$/;

/** Lower case without accents, so "Número" and "numero" are the same column. */
const normalize = (text) =>
    text
        .normalize("NFD")
        .replace(/[̀-ͯ]/g, "")
        .trim()
        .toLowerCase();

/** Quotes a cell when it has the separator, a quote or a line break. */
const csvCell = (text) => (/[;"\r\n]/.test(text) ? `"${text.replace(/"/g, '""')}"` : text);

/**
 * File the teacher downloads to fill in: one line per student enrolled this year, with the number, the name
 * (only to help, it is not read back) and the current grade, if any. The grade is written with a comma.
 */
export function gradesTemplate(enrollments) {
    const lines = enrollments.map((enrollment) => {
        const grade = enrollment.grade === null ? "" : String(enrollment.grade).replace(".", ",");
        return [enrollment.student.number, enrollment.student.name, grade].map(csvCell).join(";");
    });
    return ["numero;nome;nota", ...lines].join("\r\n") + "\r\n";
}

/**
 * Maps the rows of the file to grades and checks each one against the students enrolled in the unit this
 * academic year (the backend checks again). Returns { grades, errors, fileError }: `grades` are
 * { line, numberStudent, grade, name, previousGrade } for the valid rows, `errors` are { line, message } and
 * `fileError` is set when the header is wrong or the file is too large.
 */
export function readGrades(rows, enrollments, academicYear) {
    const [headerRow, ...dataRows] = rows;
    const header = (headerRow ?? []).map(normalize);
    const missing = REQUIRED_COLUMNS.filter((column) => !header.includes(column));
    if (missing.length > 0) {
        return { grades: [], errors: [], fileError: `Faltam colunas obrigatórias: ${missing.join(", ")}.` };
    }
    // Blank lines are skipped below, so they do not count for the limit
    if (dataRows.filter((cells) => cells.some((cell) => cell.trim() !== "")).length > MAX_GRADES) {
        return { grades: [], errors: [], fileError: `O ficheiro tem mais de ${MAX_GRADES} linhas.` };
    }

    const enrolledByNumber = new Map(enrollments.map((enrollment) => [enrollment.student.number, enrollment]));
    const lineOfNumber = new Map();
    const grades = [];
    const errors = [];

    dataRows.forEach((cells, index) => {
        if (cells.every((cell) => cell.trim() === "")) return; // blank line
        const line = index + 2; // line 1 is the header
        const value = (column) => (cells[header.indexOf(column)] ?? "").trim();
        const number = value("numero");
        const gradeText = value("nota");

        if (!number) {
            errors.push({ line, message: "Falta o número do estudante." });
            return;
        }
        if (lineOfNumber.has(number)) {
            errors.push({ line, message: `O estudante ${number} já aparece na linha ${lineOfNumber.get(number)}.` });
            return;
        }
        lineOfNumber.set(number, line);
        const enrollment = enrolledByNumber.get(number);
        if (!enrollment) {
            errors.push({ line, message: `O estudante ${number} não está inscrito nesta UC no ano letivo ${academicYear}.` });
            return;
        }
        if (!gradeText) {
            errors.push({ line, message: `Falta a nota do estudante ${number}.` });
            return;
        }
        const grade = Number(gradeText.replace(",", "."));
        if (!GRADE_PATTERN.test(gradeText) || grade < 0 || grade > 20) {
            errors.push({ line, message: `Nota inválida (“${gradeText}”): tem de estar entre 0 e 20.` });
            return;
        }
        grades.push({ line, numberStudent: number, grade, name: enrollment.student.name, previousGrade: enrollment.grade });
    });

    return { grades, errors, fileError: "" };
}
