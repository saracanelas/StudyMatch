import { useEffect, useState } from "react";
import { getUnitAssignments } from "../api";
import { isArchived } from "./assignments";
import { SelectField } from "./ui";

/**
 * Teacher / administrator: chooses a curricular unit and then one of its group assignments (trabalhos). The
 * assignments of the current year come first; the archived ones (of this or past years) come in their own group,
 * so they can still be consulted. Calls `onChange` with the chosen assignment, or null.
 * `initialSelection` ({ unitId, assignmentId }) opens the picker with that assignment already chosen.
 */
export default function AssignmentPicker({ units, onChange, onError, initialSelection = null }) {
    const [unitId, setUnitId] = useState(initialSelection ? String(initialSelection.unitId) : "");
    const [assignments, setAssignments] = useState([]);
    const [assignmentId, setAssignmentId] = useState("");
    const [isLoading, setIsLoading] = useState(Boolean(initialSelection));

    /** Selects a unit and loads its assignments, of every year. */
    async function loadUnit(id) {
        setUnitId(id);
        setAssignments([]);
        setAssignmentId("");
        onChange(null);
        if (!id) return;
        setIsLoading(true);
        try {
            const loaded = await getUnitAssignments(id, true);
            setAssignments(loaded);
        } catch (error) {
            onError(error.message);
        } finally {
            setIsLoading(false);
        }
    }

    // Opens with the assignment chosen on the "Trabalhos" page, if there is one
    useEffect(() => {
        if (!initialSelection) return undefined;
        let cancelled = false;
        getUnitAssignments(initialSelection.unitId, true)
            .then((loaded) => {
                if (cancelled) return;
                setAssignments(loaded);
                const selected = loaded.find(
                    (assignment) => String(assignment.idAssignment) === String(initialSelection.assignmentId)
                );
                if (selected) {
                    setAssignmentId(String(selected.idAssignment));
                    onChange(selected);
                }
            })
            .catch((error) => { if (!cancelled) onError(error.message); })
            .finally(() => { if (!cancelled) setIsLoading(false); });
        return () => { cancelled = true; };
        // Only when the page opens: later changes come from the selects
        // eslint-disable-next-line react-hooks/exhaustive-deps
    }, []);

    function handleSelectAssignment(id) {
        setAssignmentId(id);
        onChange(assignments.find((assignment) => String(assignment.idAssignment) === id) ?? null);
    }

    const current = assignments.filter((assignment) => !isArchived(assignment));
    const archived = assignments.filter(isArchived);

    return (
        <div className="grid gap-4 sm:grid-cols-2">
            <SelectField label="Unidade curricular" value={unitId} onChange={(event) => loadUnit(event.target.value)}>
                <option value="">Escolha uma unidade curricular</option>
                {units.map((unit) => (
                    <option key={unit.id} value={unit.id}>
                        {unit.code} · {unit.name}
                    </option>
                ))}
            </SelectField>
            <SelectField
                label="Trabalho"
                value={assignmentId}
                disabled={!unitId || isLoading || assignments.length === 0}
                onChange={(event) => handleSelectAssignment(event.target.value)}
                hint={unitId && !isLoading && assignments.length === 0 ? "Esta UC ainda não tem trabalhos." : undefined}
            >
                <option value="">{isLoading ? "A carregar…" : "Escolha um trabalho"}</option>
                {current.length > 0 && (
                    <optgroup label="Ano letivo atual">
                        {current.map((assignment) => (
                            <option key={assignment.idAssignment} value={assignment.idAssignment}>
                                {assignment.name}
                            </option>
                        ))}
                    </optgroup>
                )}
                {archived.length > 0 && (
                    <optgroup label="Arquivados">
                        {archived.map((assignment) => (
                            <option key={assignment.idAssignment} value={assignment.idAssignment}>
                                {assignment.name} ({assignment.academicYear})
                            </option>
                        ))}
                    </optgroup>
                )}
            </SelectField>
        </div>
    );
}
