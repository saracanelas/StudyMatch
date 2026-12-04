import { useState } from "react";
import {
    BrowserRouter,
    Navigate,
    Route,
    Routes,
    useLocation,
    useNavigate,
} from "react-router-dom";

import AdminLogin from "./AdminLogin.jsx";
import AdminMenu from "./AdminMenu.jsx";
import PrivateRoute from "./components/PrivateRoute.jsx";

import {
    clearAdminSession,
    getAdminSession,
    saveAdminSession,
} from "./auth.js";

function AppRoutes() {
    const [session, setSession] = useState(() => getAdminSession());

    const navigate = useNavigate();
    const location = useLocation();

    const isAuthenticated = Boolean(session?.adminEmail);

    function handleLogin(email) {
        const newSession = saveAdminSession(email);

        setSession(newSession);

        // After login, redirect to the originally requested page
        const destination = location.state?.from?.pathname || "/admin";

        navigate(destination, { replace: true });
    }

    function handleLogout() {
        clearAdminSession();
        setSession(null);

        navigate("/login", { replace: true });
    }

    return (
        <Routes>
            <Route
                path="/login"
                element={
                    isAuthenticated ? (
                        <Navigate to="/admin" replace />
                    ) : (
                        <AdminLogin onLogin={handleLogin} />
                    )
                }
            />

            <Route element={<PrivateRoute isAuthenticated={isAuthenticated} />}>
                <Route
                    path="/admin"
                    element={
                        <AdminMenu
                            adminEmail={session?.adminEmail}
                            onLogout={handleLogout}
                        />
                    }
                />
            </Route>

            <Route
                path="*"
                element={
                    <Navigate
                        to={isAuthenticated ? "/admin" : "/login"}
                        replace
                    />
                }
            />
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
