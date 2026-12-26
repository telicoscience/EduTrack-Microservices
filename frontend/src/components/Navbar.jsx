import { Link, NavLink, useNavigate } from "react-router-dom";
import { useAuth } from "../context/useAuth";
import { getNavigationItems } from "../navigation/roleNavigation";

export default function Navbar() {
  const { user, signOut } = useAuth();
  const navigate = useNavigate();
  const items = getNavigationItems(user?.role);

  function handleSignOut() {
    signOut();
    navigate("/login");
  }

  return (
    <header className="site-header">
      <a href="#main-content" className="skip-link">
        Skip to main content
      </a>
      <nav aria-label="Main navigation">
        <div className="nav-inner">
          <Link to="/" className="brand">EduTrack</Link>
          <div className="nav-links">
            {items.map((item) => (
              <NavLink key={item.to} to={item.to} end={item.end}>
                {item.label}
              </NavLink>
            ))}
          </div>
          {user ? (
            <div className="nav-user">
              <span className="nav-identity" title={user.email}>
                <span className="badge nav-role-badge">{user.role}</span>
              </span>
              <button type="button" className="nav-signout" onClick={handleSignOut}>
                Sign out
              </button>
            </div>
          ) : (
            <NavLink to="/login" className="nav-signin">Sign in</NavLink>
          )}
        </div>
      </nav>
    </header>
  );
}
