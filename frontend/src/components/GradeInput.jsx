import { useState } from "react";
import { cx } from "./cx";
import { CheckIcon } from "./Icons";

/**
 * Editable grade (0-20). Shows a save button while the value differs from the stored grade;
 * Enter saves, an empty field clears the grade.
 */
export default function GradeInput({ grade, onSave, label }) {
    const stored = grade === null || grade === undefined ? "" : String(grade);
    const [value, setValue] = useState(stored);
    const [isSaving, setIsSaving] = useState(false);
    const [invalid, setInvalid] = useState(false);

    // Follows the stored grade when it changes elsewhere
    const [lastStored, setLastStored] = useState(stored);
    if (stored !== lastStored) {
        setLastStored(stored);
        setValue(stored);
        setInvalid(false);
    }

    const isDirty = value.trim() !== stored;

    async function save() {
        const text = value.trim().replace(",", ".");
        const number = text === "" ? null : Number(text);
        if (number !== null && (Number.isNaN(number) || number < 0 || number > 20)) {
            setInvalid(true);
            return;
        }
        setInvalid(false);
        setIsSaving(true);
        try {
            await onSave(number);
            setValue(number === null ? "" : String(number));
        } finally {
            setIsSaving(false);
        }
    }

    return (
        <div className="flex items-center gap-1.5">
            <input
                type="text"
                inputMode="decimal"
                value={value}
                placeholder="—"
                aria-label={label}
                aria-invalid={invalid}
                title={invalid ? "A nota tem de estar entre 0 e 20" : "Nota de 0 a 20 (vazio para apagar)"}
                onChange={(event) => {
                    setValue(event.target.value);
                    setInvalid(false);
                }}
                onKeyDown={(event) => {
                    if (event.key === "Enter") {
                        event.preventDefault();
                        if (isDirty) save();
                    }
                    if (event.key === "Escape") setValue(stored);
                }}
                className={cx(
                    "h-9 w-[4.5rem] rounded-lg border bg-field px-2 text-center text-sm font-semibold outline-none transition focus:ring-3",
                    invalid ? "border-red-400 text-red-700 focus:ring-red-200" : "border-line focus:border-brand focus:ring-brand/15"
                )}
            />
            <button
                type="button"
                onClick={save}
                disabled={!isDirty || isSaving}
                aria-label={`Guardar ${label}`}
                title="Guardar nota"
                className={cx(
                    "grid size-9 place-items-center rounded-lg transition-colors",
                    isDirty ? "bg-brand text-white hover:bg-brand-dark" : "pointer-events-none opacity-0"
                )}
            >
                <CheckIcon size={16} strokeWidth={2.4} />
            </button>
        </div>
    );
}