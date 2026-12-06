import { useState } from "react";
import { createAdmin, updateAdmin } from "../api";
import { Button, ErrorBanner, Field, FormPage, SectionTitle } from "../components/ui";
import { CheckIcon, PlusIcon } from "../components/Icons";

/**
 * "Novo administrador" / "Editar administrador" page: name, e-mail and password, like the teacher and student forms.
 * Pass `admin` to edit it; then the password is optional and, left empty, the current one is kept.
 */
export default function AdminFormPage({ admin, onCancel, onSaved }) {
    const isEditing = Boolean(admin);
    const [form, setForm] = useState({ name: admin?.name ?? "", email: admin?.email ?? "", password: "" });
    const [errorMessage, setErrorMessage] = useState("");
    const [isSaving, setIsSaving] = useState(false);

    const update = (field) => (event) => setForm((current) => ({ ...current, [field]: event.target.value }));

    /** Creates or updates the administrator; the server's message (e-mail in use, short password) is shown on error. */
    async function handleSubmit(event) {
        event.preventDefault();
        setIsSaving(true);
        setErrorMessage("");
        try {
            const data = { name: form.name.trim(), email: form.email.trim(), password: form.password };
            const saved = isEditing ? await updateAdmin(admin.id, data) : await createAdmin(data);
            await onSaved(saved, isEditing);
        } catch (error) {
            setErrorMessage(error.message);
            setIsSaving(false);
        }
    }

    return (
        <FormPage
            breadcrumb={["Administradores", isEditing ? "Editar administrador" : "Novo administrador"]}
            title={isEditing ? "Editar administrador" : "Novo administrador"}
            description={
                isEditing
                    ? "Atualize o nome, o email ou a palavra-passe do administrador."
                    : "Registe um administrador com nome, email e palavra-passe. Terá acesso a todo o painel de administração."
            }
            showRequiredHint
            onClose={onCancel}
            onSubmit={handleSubmit}
            footerNote={
                isImporting
                    ? "A importar… não feche a página até terminar."
                    : "Os estudantes válidos são criados um a um."
            }
            actions={
                <>
                    <Button size="lg" onClick={onCancel}>Cancelar</Button>
                    <Button size="lg" variant="primary" type="submit" disabled={isSaving}>
                        {isEditing ? <CheckIcon size={18} /> : <PlusIcon size={18} />}
                        {isSaving ? "A guardar…" : isEditing ? "Guardar alterações" : "Criar administrador"}
                    </Button>
                </>
            }
        >
            <ErrorBanner message={errorMessage} />

            <section className="space-y-5">
                <SectionTitle title="Dados do administrador" aside={isEditing ? `${admin.name} · ${admin.email}` : undefined} />
                <Field label="Nome completo" required maxLength={100} placeholder="Ex.: Marta Sousa" value={form.name} onChange={update("name")} />
                <Field
                    label="Email"
                    type="email"
                    required
                    maxLength={100}
                    placeholder="Ex.: marta.sousa@studymatch.pt"
                    value={form.email}
                    onChange={update("email")}
                    hint="Único no sistema: não pode ser o email de outro administrador, docente ou estudante."
                />
                <Field
                    label="Palavra-passe"
                    type="password"
                    required={!isEditing}
                    minLength={8}
                    maxLength={72}
                    autoComplete="new-password"
                    placeholder={isEditing ? "Deixe vazio para manter a atual" : "Mínimo de 8 caracteres"}
                    value={form.password}
                    onChange={update("password")}
                    hint={
                        isEditing
                            ? "Deixe vazio para manter a palavra-passe atual. Uma nova tem de ter pelo menos 8 caracteres."
                            : "O administrador inicia sessão com o email e esta palavra-passe. É guardada cifrada e não pode ser consultada depois."
                    }
                />
            </section>
        </FormPage>
    );
}
