import { useEffect, useState } from "react";
import { BrowserRouter, Navigate, Route, Routes, useLocation, useNavigate } from "react-router-dom";
import { setSessionExpiredHandler } from "./api.js";
import { logout } from "./authApi.js";
import AdminMenu from "./AdminMenu.jsx";
import Login from "./Login.jsx";
import StudentMenu from "./StudentMenu.jsx";
import TeacherMenu from "./TeacherMenu.jsx";
import PrivateRoute from "./components/PrivateRoute.jsx";

import { ROLES, clearSession, getSession, homePathFor, saveSession } from "./auth.js";

/** "/admin" and "/admin/x" belong to the admin area; "/administrator" does not. */
function isInsideArea(pathname, home) {
    return pathname === home || pathname.startsWith(`${home}/`);
}

function AppRoutes() {
    const [session, setSession] = useState(() => getSession());
    const navigate = useNavigate();
    const location = useLocation();

    const role = session?.role ?? null;

    // When the backend answers 401 (expired session), clear the session and go back to the login
    useEffect(() => {
        setSessionExpiredHandler((reason) => {
            clearSession();
            setSession(null);
            navigate("/login", { replace: true, state: { expired: true, reason } });
        });
        return () => setSessionExpiredHandler(null);
    }, [navigate]);

    function handleLogin(user) {
        const newSession = saveSession(user);
        setSession(newSession);

        // Return to the requested page, but only if it belongs to the user's type.
        const home = homePathFor(newSession.role);
        const requested = location.state?.from?.pathname;
        const destination = requested && isInsideArea(requested, home) ? requested : home;

        navigate(destination, { replace: true });
    }

    /** The admin edited their own name or e-mail: the stored session gets them too (the server already has them). */
    function handleOwnDataChange({ name, email }) {
        setSession((current) => saveSession({ ...current, name, email }));
    }

    function handleLogout() {
        logout(); // closes the session on the server
        clearSession();
        setSession(null);
        navigate("/login", { replace: true });
    }

    return (
        <Routes>
            <Route
                path="/login"
                element={role ? <Navigate to={homePathFor(role)} replace /> : <Login onLogin={handleLogin} />}
            />

            <Route element={<PrivateRoute role={role} allowedRole={ROLES.ADMIN} />}>
                <Route
                    path="/admin"
                    element={
                        <AdminMenu
                            adminId={session?.id}
                            adminEmail={session?.email}
                            onLogout={handleLogout}
                            onOwnDataChange={handleOwnDataChange}
                        />
                    }
                />
            </Route>

            <Route element={<PrivateRoute role={role} allowedRole={ROLES.TEACHER} />}>
                <Route path="/teacher" element={<TeacherMenu user={session} onLogout={handleLogout} />} />
            </Route>

            <Route element={<PrivateRoute role={role} allowedRole={ROLES.STUDENT} />}>
                <Route path="/student" element={<StudentMenu user={session} onLogout={handleLogout} />} />
            </Route>

            <Route path="*" element={<Navigate to={role ? homePathFor(role) : "/login"} replace />} />
        </Routes>
    );
}

export default function App() {
    return (
        <BrowserRouter>
            <AppRoutes />
        </BrowserRouter>
    );
}