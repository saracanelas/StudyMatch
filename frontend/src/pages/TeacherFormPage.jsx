import { useState } from "react";
import { createTeacher, updateTeacher } from "../api";
import AssociationPicker from "../components/AssociationPicker";
import { Button, ErrorBanner, Field, FormPage, SectionTitle } from "../components/ui";
import { CheckIcon, PlusIcon } from "../components/Icons";

const UC_NOUN = { singular: "UC", plural: "UCs", gender: "f" };

/** "Adicionar docente" / "Editar docente" page. Pass `teacher` to edit it. */
export default function TeacherFormPage({ teacher, units, onCancel, onSaved }) {
    const isEditing = Boolean(teacher);
    const [form, setForm] = useState({
        name: teacher?.name ?? "",
        email: teacher?.email ?? "",
        password: "",
    });
    const [unitIds, setUnitIds] = useState(teacher?.unitIds ?? []);
    const [errorMessage, setErrorMessage] = useState("");
    const [isSaving, setIsSaving] = useState(false);

    const update = (field) => (event) => setForm((current) => ({ ...current, [field]: event.target.value }));

    /** Creates or updates the teacher (name, e-mail and taught UCs). */
    async function handleSubmit(event) {
        event.preventDefault();
        setIsSaving(true);
        setErrorMessage("");
        try {
            const data = {
                name: form.name.trim(),
                email: form.email.trim(),
                unitIds,
                ...(form.password ? { password: form.password } : {}),
            };
            // One request each way: the teacher and their UCs are saved together or not at all
            const teacherId = isEditing
                ? (await updateTeacher(teacher.id, data)).id
                : (await createTeacher(data)).id;
            await onSaved({ id: teacherId }, isEditing);
        } catch (error) {
            setErrorMessage(error.message);
            setIsSaving(false);
        }
    }

    const selectedCount = unitIds.length;

    return (
        <FormPage
            breadcrumb={["Docentes", isEditing ? "Editar docente" : "Adicionar docente"]}
            title={isEditing ? "Editar docente" : "Adicionar docente"}
            description={
                isEditing
                    ? "Atualize os dados do docente e gerencie as UCs que leciona."
                    : "Registe um docente com nome e email. Pode associá-lo às UCs que leciona agora ou mais tarde."
            }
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
                <Field
                    label="Palavra-passe"
                    type="password"
                    minLength={8}
                    maxLength={72}
                    autoComplete="new-password"
                    required={!isEditing}
                    placeholder="Introduza a palavra-passe"
                    value={form.password}
                    onChange={update("password")}
                    hint="O docente inicia sessão com esta palavra-passe. Deixe vazio para manter a atual."
                />
            </section>

            <section className="space-y-5">
                <SectionTitle
                    title="UCs lecionadas"
                    aside={isEditing ? `${selectedCount} UCs` : `${selectedCount} selecionada${selectedCount === 1 ? "" : "s"}`}
                    description={
                        isEditing
                            ? "Associe ou desassocie UCs deste docente. Desassociar não elimina a UC do catálogo."
                            : "Selecione as UCs que o docente leciona. Uma UC pode ter vários docentes."
                    }
                />
                <AssociationPicker
                    mode={isEditing ? "edit" : "create"}
                    items={units}
                    initialIds={teacher?.unitIds}
                    selectedIds={unitIds}
                    onChange={setUnitIds}
                    searchPlaceholder={isEditing ? "Pesquisar UCs para associar…" : "Pesquisar UCs por nome ou código…"}
                    catalogTitle="UCs do catálogo"
                    associatedTitle="UCs lecionadas"
                    noun={UC_NOUN}
                    emptyCatalogText="Ainda não há UCs no catálogo. Pode criar o docente e associar UCs depois."
                    browseAvailable
                    availableTitle="UCs disponíveis para associar"
                />
            </section>
        </FormPage>
    );
}