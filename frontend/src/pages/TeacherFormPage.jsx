import { useState } from "react";
import { createTeacher, updateTeacher } from "../api";
import { Button, ErrorBanner, Field, FormPage, SectionTitle } from "../components/ui";
import { CheckIcon, PlusIcon } from "../components/Icons";

/** "Adicionar docente" / "Editar docente" page. Pass `teacher` to edit it. */
export default function TeacherFormPage({ teacher, onCancel, onSaved }) {
    const isEditing = Boolean(teacher);
    const [form, setForm] = useState({
        name: teacher?.name ?? "",
        email: teacher?.email ?? "",
    });
    const [errorMessage, setErrorMessage] = useState("");
    const [isSaving, setIsSaving] = useState(false);

    const update = (field) => (event) => setForm((current) => ({ ...current, [field]: event.target.value }));

    /** Creates or updates the teacher. */
    async function handleSubmit(event) {
        event.preventDefault();
        setIsSaving(true);
        setErrorMessage("");
        try {
            const data = { name: form.name.trim(), email: form.email.trim() };
            const saved = isEditing ? await updateTeacher(teacher.id, data) : await createTeacher(data);
            await onSaved(saved, isEditing);
        } catch (error) {
            setErrorMessage(error.message);
            setIsSaving(false);
        }
    }

    return (
        <FormPage
            breadcrumb={["Docentes", isEditing ? "Editar docente" : "Adicionar docente"]}
            title={isEditing ? "Editar docente" : "Adicionar docente"}
            description={isEditing ? "Atualize o nome e o email do docente." : "Registe um docente com nome e email."}
            showRequiredHint
            onClose={onCancel}
            onSubmit={handleSubmit}
            footerNote={isEditing ? "As alterações só são aplicadas ao guardar." : "Os dados só são guardados após a criação."}
            actions={
                <>
                    <Button size="lg" onClick={onCancel}>Cancelar</Button>
                    <Button size="lg" variant="primary" type="submit" disabled={isSaving}>
                        {isEditing ? <CheckIcon size={18} /> : <PlusIcon size={18} />}
                        {isSaving ? "A guardar…" : isEditing ? "Guardar alterações" : "Criar docente"}
                    </Button>
                </>
            }
        >
            <ErrorBanner message={errorMessage} />

            <section className="space-y-5">
                <SectionTitle title="Dados do docente" aside={isEditing ? `${teacher.name} · ${teacher.email}` : undefined} />
                <Field label="Nome completo" required maxLength={100} placeholder="Ex.: Rui Silva" value={form.name} onChange={update("name")} />
                <Field
                    label="Email"
                    type="email"
                    required
                    maxLength={100}
                    placeholder="Ex.: rui.silva@studymatch.pt"
                    value={form.email}
                    onChange={update("email")}
                    hint="Único no sistema."
                />
            </section>
        </FormPage>
    );
}