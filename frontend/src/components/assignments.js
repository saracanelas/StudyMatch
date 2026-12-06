import { ASSIGNMENT_STATUS } from "../api";

/** How each state of an assignment is shown, with the tone of its CountPill. */
export const STATUS_LABELS = {
    [ASSIGNMENT_STATUS.OPEN]: { label: "Aberto", tone: "sky" },
    [ASSIGNMENT_STATUS.GROUPS_FORMED]: { label: "Grupos formados", tone: "brand" },
    [ASSIGNMENT_STATUS.ARCHIVED]: { label: "Arquivado", tone: "page" },
};

/** The academic year of a date, as the backend writes it: it starts on 1 September ("2026/27"). */
export function academicYearOf(date = new Date()) {
    const startYear = date.getMonth() >= 8 ? date.getFullYear() : date.getFullYear() - 1;
    return `${startYear}/${String((startYear + 1) % 100).padStart(2, "0")}`;
}

/** True when the assignment can only be consulted. */
export function isArchived(assignment) {
    return assignment?.status === ASSIGNMENT_STATUS.ARCHIVED;
}

/** "SQ · Projeto 1" */
export function assignmentLabel(assignment) {
    return `${assignment.codeUnit} · ${assignment.name}`;
}
