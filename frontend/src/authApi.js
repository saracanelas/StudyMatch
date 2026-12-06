import { ROLES } from "./auth.js";

export async function login(email, password) {
    let response;
    try {
        response = await fetch("/api/auth/login", {
            method: "POST",
            credentials: "same-origin",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({ email: email.trim(), password }),
        });
    } catch {
        throw new Error("Não foi possível contactar o servidor. Verifique a ligação e tente novamente.");
    }

    let data = {};
    try {
        data = await response.json();
    } catch {
        // Not JSON (e.g. an error page from a proxy): the status code below decides the message
    }

    if (response.status === 401) throw new Error("Email ou palavra-passe incorretos.");
    if (response.status === 400) throw new Error(data.error || "Indique o email e a palavra-passe.");
    if (!response.ok) throw new Error(data.error || "Não foi possível iniciar sessão. Verifique se o servidor está ativo.");

    if (!Object.values(ROLES).includes(data.role) || data.id === null || data.id === undefined) {
        throw new Error("Resposta inesperada do servidor. Tente novamente.");
    }
    return {
        role: data.role,
        id: data.id,
        name: data.name,
        email: data.email ?? email.trim(),
        studentNumber: data.studentNumber ?? null,
    };
}

/** Ends the session on the server. If it fails, the user still leaves on the browser side. */
export async function logout() {
    try {
        await fetch("/api/auth/logout", { method: "POST", credentials: "same-origin" });
    } catch {
        // No connection: the server session expires on its own
    }
}
