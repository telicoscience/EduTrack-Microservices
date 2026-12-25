import { Link, NavLink, useNavigate } from "react-router-dom";
import { useAuth } from "../context/useAuth";

export default function Navbar() {
  const { user, signOut } = useAuth();
  const navigate = useNavigate();

  function handleSignOut() {
    signOut();
    navigate("/login");
  }

  return (
    <nav aria-label="Main">
      <div className="nav-inner">
        <Link to="/" className="brand">EduTrack</Link>
        <NavLink to="/">Dashboard</NavLink>
        <NavLink to="/students" end>Students</NavLink>
        <NavLink to="/classrooms">Classrooms</NavLink>
        <NavLink to="/gradebook">Gradebook</NavLink>
        <NavLink to="/analytics">Analytics</NavLink>
        <NavLink to="/students/new">Create Student</NavLink>
        <NavLink to="/students/search">Search</NavLink>
        <NavLink to="/api-status">API Status</NavLink>
        {user ? (
          <span className="nav-user">
            <span className="badge">{user.role}</span>{" "}
            <button type="button" className="nav-signout" onClick={handleSignOut}>Sign out</button>
          </span>
        ) : (
          <NavLink to="/login">Sign in</NavLink>
        )}
      </div>
    </nav>
  );
}
