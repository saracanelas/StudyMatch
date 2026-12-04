const SESSION_KEY = "studymatch.authSession";
const LEGACY_SESSION_KEY = "studymatch.adminEmail";

export const ROLES = { ADMIN: "ADMIN", TEACHER: "TEACHER", STUDENT: "STUDENT" };

const HOME_PATHS = {
    [ROLES.ADMIN]: "/admin",
    [ROLES.TEACHER]: "/teacher",
    [ROLES.STUDENT]: "/student",
};

export function homePathFor(role) {
    return HOME_PATHS[role] ?? "/login";
}

function isValidSession(session) {
    return (
        Boolean(session) &&
        Object.values(ROLES).includes(session.role) &&
        session.id !== null &&
        session.id !== undefined &&
        typeof session.email === "string" &&
        session.email.trim() !== ""
    );
}

/** Retrieves the current admin session*/
export function getSession() {
    try {
        const storedSession = sessionStorage.getItem(SESSION_KEY);
        if (!storedSession) return null;
        const session = JSON.parse(storedSession);
        return isValidSession(session) ? session : null;
    } catch {
        return null;
    }
}

export function saveSession(user) {
    const session = {
        role: user.role,
        id: user.id,
        name: user.name ?? "",
        email: user.email.trim(),
        studentNumber: user.studentNumber ?? null,
        authenticatedAt: new Date().toISOString(),
    };
    try {
        sessionStorage.setItem(SESSION_KEY, JSON.stringify(session));
        sessionStorage.removeItem(LEGACY_SESSION_KEY);
    } catch {
        //The application will continue using the in-memory session
    }
    return session;
}

export function clearSession() {
    try {
        sessionStorage.removeItem(SESSION_KEY);
        sessionStorage.removeItem(LEGACY_SESSION_KEY);
    } catch {
        //The application also clears the session from memory
    }
}