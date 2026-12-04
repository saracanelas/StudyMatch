const SESSION_KEY = "studymatch.authSession";
const LEGACY_SESSION_KEY = "studymatch.adminEmail";

/**
 * Retrieves the current admin session
 */
export function getAdminSession() {
    try {
        const storedSession = sessionStorage.getItem(SESSION_KEY);

        if (storedSession) {
            const session = JSON.parse(storedSession);

            return typeof session?.adminEmail === "string" &&
                session.adminEmail.trim()
                ? session
                : null;
        }

        // Migrate the session from the previous version
        const legacyEmail = sessionStorage.getItem(LEGACY_SESSION_KEY);

        if (legacyEmail?.trim()) {
            const migratedSession = {
                adminEmail: legacyEmail.trim(),
                authenticatedAt: null,
            };

            saveAdminSession(migratedSession.adminEmail);
            sessionStorage.removeItem(LEGACY_SESSION_KEY);

            return migratedSession;
        }
    } catch {
        return null;
    }

    return null;
}

/**
 * Saves the admin session after successful authentication
 */
export function saveAdminSession(adminEmail) {
    const session = {
        adminEmail: adminEmail.trim(),
        authenticatedAt: new Date().toISOString(),
    };

    try {
        sessionStorage.setItem(
            SESSION_KEY,
            JSON.stringify(session)
        );

        sessionStorage.removeItem(LEGACY_SESSION_KEY);
    } catch {
        //The application will continue using the in-memory session
    }

    return session;
}

/**
 * Clears and terminates the current admin session
 */
export function clearAdminSession() {
    try {
        sessionStorage.removeItem(SESSION_KEY);
        sessionStorage.removeItem(LEGACY_SESSION_KEY);
    } catch {
        //The application also clears the session from memory
    }
}
