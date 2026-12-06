import { QUIZ_ROLES } from "../data/quizQuestions";
import { formatGrade } from "./format";

/** 
 * Protects a cell: if it contains ; " or a line break, wraps it in quotation marks. 
 */
function escapeCell(value) {
    const text = String(value ?? "");
    return /[;"\r\n]/.test(text) ? `"${text.replace(/"/g, '""')}"` : text;
}

/** 
 * A grade or average for a cell: formatted like on screen ("15,5"), or empty when there is none.
 */
function gradeCell(value) {
    return value === null || value === undefined ? "" : formatGrade(value);
}

/**
 * Turns the saved groups into CSV text, one row per student. With roles the columns are the group, the student,
 * the role and the averages; in cold start mode the last column is the quiz profile and there are no averages.
 */
export function groupsToCsv(groups, isColdStart) {
    const header = isColdStart
        ? ["Grupo", "Número", "Aluno", "Perfil do quiz"]
        : ["Grupo", "Número", "Aluno", "Role", "Média do aluno", "Média do grupo"];

    const rows = groups.flatMap((group) =>
        group.members.map((member) =>
            isColdStart
                ? [
                      group.groupNumber,
                      member.studentNumber,
                      member.nameStudent,
                      member.role ? (QUIZ_ROLES[member.role]?.label ?? member.role) : "sem quiz",
                  ]
                : [
                      group.groupNumber,
                      member.studentNumber,
                      member.nameStudent,
                      member.role ?? "sem role",
                      gradeCell(member.gradeAverage),
                      gradeCell(group.gradeAverage),
                  ]
        )
    );

    return [header, ...rows].map((row) => row.map(escapeCell).join(";")).join("\r\n");
}

/**
 * Makes the browser download the text as a .csv file.
 */
export function downloadCsv(filename, content) {
    const blob = new Blob(["\uFEFF" + content], { type: "text/csv;charset=utf-8" });
    const url = URL.createObjectURL(blob);
    const link = document.createElement("a");
    link.href = url;
    link.download = filename;
    link.click();
    URL.revokeObjectURL(url);
}