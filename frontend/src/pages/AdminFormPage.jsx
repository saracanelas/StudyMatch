import { useState } from "react";
import { createAdmin } from "../api";
import { Button, ErrorBanner, Field, FormPage, SectionTitle } from "../components/ui";
import { PlusIcon } from "../components/Icons";

/** "Novo administrador" page: name, e-mail and password, like the teacher and student forms. */
export default function AdminFormPage({ onCancel, onSaved }) {
    const [form, setForm] = useState({ name: "", email: "", password: "" });
    const [errorMessage, setErrorMessage] = useState("");
    const [isSaving, setIsSaving] = useState(false);

    const update = (field) => (event) => setForm((current) => ({ ...current, [field]: event.target.value }));

    /** Creates the administrator; the server's message (e-mail in use, short password) is shown on error. */
    async function handleSubmit(event) {
        event.preventDefault();
        setIsSaving(true);
        setErrorMessage("");
        try {
            const saved = await createAdmin({ name: form.name.trim(), email: form.email.trim(), password: form.password });
            await onSaved(saved);
        } catch (error) {
            setErrorMessage(error.message);
            setIsSaving(false);
        }
    }

    return (
        <FormPage
            breadcrumb={["Administradores", "Novo administrador"]}
            title="Novo administrador"
            description="Registe um administrador com nome, email e palavra-passe. Terá acesso a todo o painel de administração."
            showRequiredHint
            onClose={onCancel}
            onSubmit={handleSubmit}
            footerNote="Os dados só são guardados após a criação."
            actions={
                <>
                    <Button size="lg" onClick={onCancel}>Cancelar</Button>
                    <Button size="lg" variant="primary" type="submit" disabled={isSaving}>
                        <PlusIcon size={18} />
                        {isSaving ? "A guardar…" : "Criar administrador"}
                    </Button>
                </>
            }
        >
            <ErrorBanner message={errorMessage} />

            <section className="space-y-5">
                <SectionTitle title="Dados do administrador" />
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
                    required
                    minLength={8}
                    maxLength={72}
                    autoComplete="new-password"
                    placeholder="Mínimo de 8 caracteres"
                    value={form.password}
                    onChange={update("password")}
                    hint="O administrador inicia sessão com o email e esta palavra-passe. É guardada cifrada e não pode ser consultada depois."
                />
            </section>
        </FormPage>
    );
}
