import { Link, useLocation } from "react-router-dom";
import { useAuth } from "../context/useAuth";

export default function RequireManager({ feature, children }) {
  const { user } = useAuth();
  const location = useLocation();

  if (!user) {
    return (
      <section>
        <h1>{feature}</h1>
        <p className="error" role="alert">
          Sign in as a school manager (MANAGER) to access this feature.
        </p>
        <p style={{ marginTop: 16 }}>
          <Link className="button" to="/login" state={{ from: location.pathname }}>
            Sign in
          </Link>
        </p>
      </section>
    );
  }

  if (user.role !== "MANAGER") {
    return (
      <section>
        <h1>Access Restricted</h1>
        <p className="error" role="alert">
          {feature} is restricted to school managers (MANAGER). Your current role is {user.role}.
        </p>
        <p style={{ marginTop: 16 }}>
          <Link className="button secondary" to="/">Back to Home</Link>
        </p>
      </section>
    );
  }

  return children;
}
