import { Link, NavLink, useNavigate } from "react-router-dom";
import { useAuth } from "../context/useAuth";

export default function Navbar() {
  const { user, signOut } = useAuth();
  const navigate = useNavigate();
  const isManager = user?.role === "MANAGER";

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
        {isManager && <NavLink to="/teachers">Teachers</NavLink>}
        {isManager && <NavLink to="/subjects">Subjects</NavLink>}
        {isManager && <NavLink to="/academic-periods">Academic Periods</NavLink>}
        <NavLink to="/gradebook">Gradebook</NavLink>
        <NavLink to="/analytics">Analytics</NavLink>
        {isManager && <NavLink to="/students/new">Create Student</NavLink>}
        {isManager && <NavLink to="/students/search">Search</NavLink>}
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
