
import { Navigate, Outlet, useLocation } from "react-router-dom";

export default function PrivateRoute({ role, allowedRole }) {
    const location = useLocation();

    if (!role || role !== allowedRole) {
        return < Navigate to="/login" replace state={{ from: location }} />;
    }
    return <Outlet />;
}
