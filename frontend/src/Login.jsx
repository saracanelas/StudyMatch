import { useState } from "react";
import { login } from "./authApi.js"; 
import { Brand, Button, ErrorBanner, Field } from "./components/ui.jsx";
import { useLocation } from "react-router-dom";

/** Administrator login page; calls `onLogin(email)` after a successful login. */
export default function Login({ onLogin }) {
    const [email, setEmail] = useState("");
    const [password, setPassword] = useState("");
    const location = useLocation();

    // Shows a notice when the user was sent here because the session ended
    // (with the server's reason when there is one, e.g. a deactivated teacher account)
    const [error, setError] = useState(
        location.state?.expired ? location.state.reason || "A sua sessão expirou. Inicie sessão novamente." : ""
    );
    const [isSubmitting, setIsSubmitting] = useState(false);

    async function handleSubmit(event) {
        event.preventDefault();
        setError("");
        setIsSubmitting(true);
        try {
            const user = await login(email, password);
            onLogin(user);
        } catch (err) {
            // Keep the form visible and show the error to the user
            setError(err.message);
            setPassword("");
            setIsSubmitting(false);
        }
    }

    return (
        <div className="grid min-h-screen place-items-center bg-page px-4 py-10">
            <div className="w-full max-w-md">
                <div className="mb-8 flex justify-center">
                    <Brand size="lg" />
                </div>

                <form onSubmit={handleSubmit} className="rounded-2xl border border-line bg-surface p-8 shadow-[0_1px_2px_rgba(37,34,47,0.04)]">
                    <h1 className="text-2xl font-bold tracking-tight">Bem-vindo(a) de volta</h1>
                    <p className="mt-1.5 text-sm text-muted">Inicie sessão com a sua conta de estudante, docente ou administrador.</p>

                    <div className="mt-7 space-y-5">
                        <Field
                            label="Email"
                            type="email"
                            value={email}
                            onChange={(event) => setEmail(event.target.value)}
                            autoComplete="email"
                            placeholder="nome@studymatch.pt"
                            required
                        />
                        <Field
                            label="Palavra-passe"
                            type="password"
                            value={password}
                            onChange={(event) => setPassword(event.target.value)}
                            autoComplete="current-password"
                            required
                        />
                        <ErrorBanner message={error} />
                    </div>

                    <Button type="submit" variant="primary" size="lg" disabled={isSubmitting} className="mt-7 w-full">
                        {isSubmitting ? "A entrar…" : "Entrar"}
                    </Button>
                </form>

                <p className="mt-6 text-center text-xs text-muted">Boas ligações começam aqui.</p>
            </div>
        </div>
    );
}
