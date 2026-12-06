import { useEffect, useState } from "react";
import { getStudentAssignments, getStudentGroup } from "../api";
import { Card, ErrorBanner, Notice, PageHeader, SectionTitle, SelectField } from "../components/ui";
import { initials } from "../components/format";
import { InfoIcon } from "../components/Icons";
import { assignmentLabel } from "../components/assignments";

/**
 * Page where a student sees their group in a group assignment (trabalho) of this academic year and who their
 * colleagues are. Each assignment has its own groups.
 * Roles are never shown: the endpoint used does not even send them.
 * `studentNumber` is always the one of the logged-in student.
 */
export default function StudentGroupPage({ studentNumber }) {
    const [isLoadingAssignments, setIsLoadingAssignments] = useState(true);
    const [assignments, setAssignments] = useState([]);
    const [selectedId, setSelectedId] = useState("");
    const [group, setGroup] = useState(null);
    const [error, setError] = useState("");
    const [info, setInfo] = useState("");

    useEffect(() => {
        let cancelled = false;
        getStudentAssignments(studentNumber)
            .then((studentAssignments) => {
                if (!cancelled) setAssignments(studentAssignments);
            })
            .catch((err) => {
                if (!cancelled) setError(err.message);
            })
            .finally(() => {
                if (!cancelled) setIsLoadingAssignments(false);
            });
        return () => { cancelled = true; };
    }, [studentNumber]);

    /** Loads the student's group in the chosen assignment. */
    async function handleOpenAssignment(assignmentId) {
        setSelectedId(assignmentId);
        setGroup(null);
        setError("");
        setInfo("");
        if (!assignmentId) return;
        try {
            setGroup(await getStudentGroup(assignmentId, studentNumber));
        } catch (err) {
            // "not formed yet" is expected while the teacher has not saved the groups: shown as information
            if (err.message.includes("ainda não foram formados")) {
                setInfo(err.message + ". Volta mais tarde.");
            } else {
                setError(err.message);
            }
        }
    }

    return (
        <div className="mx-auto max-w-[880px]">
            <PageHeader
                title="O meu grupo"
                description="Vê o teu grupo e os teus colegas em cada trabalho de grupo."
            />

            <div className="mt-4">
                <ErrorBanner message={error} />
            </div>

            {isLoadingAssignments && <p className="py-12 text-center text-sm text-muted">A carregar os trabalhos…</p>}

            {!isLoadingAssignments && (
                <Card className="mt-2 space-y-5">
                    {assignments.length === 0 ? (
                        <Notice icon={InfoIcon}>Não tens nenhum trabalho de grupo este ano letivo.</Notice>
                    ) : (
                        <SelectField label="Trabalho" value={selectedId} onChange={(event) => handleOpenAssignment(event.target.value)}>
                            <option value="">Escolhe um trabalho</option>
                            {assignments.map((assignment) => (
                                <option key={assignment.idAssignment} value={assignment.idAssignment}>
                                    {assignmentLabel(assignment)}
                                </option>
                            ))}
                        </SelectField>
                    )}

                    {info && <Notice icon={InfoIcon}>{info}</Notice>}

                    {group && (
                        <>
                            <SectionTitle title={`Grupo ${group.groupNumber}`} aside={`${group.members.length} membros`} />
                            <ul className="overflow-hidden rounded-lg border border-line">
                                {group.members.map((member) => (
                                    <li key={member.studentNumber} className="flex items-center gap-3 border-b border-line px-4 py-3 last:border-b-0">
                                        <span className="grid size-8 shrink-0 place-items-center rounded-full bg-brand-soft text-xs font-semibold text-brand">
                                            {initials(member.nameStudent ?? "")}
                                        </span>
                                        <span className="flex-1 text-sm font-medium">
                                            {member.nameStudent ?? "—"}
                                            {member.studentNumber === studentNumber && <span className="ml-2 text-xs text-brand">(eu)</span>}
                                        </span>
                                        <span className="text-xs text-muted">{member.studentNumber}</span>
                                    </li>
                                ))}
                            </ul>
                        </>
                    )}
                </Card>
            )}
        </div>
    );
}