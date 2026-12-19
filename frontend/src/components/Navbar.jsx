import { Link, NavLink } from "react-router-dom";

export default function Navbar() {
  return (
    <nav aria-label="Main">
      <div className="nav-inner">
        <Link to="/" className="brand">EduTrack</Link>
        <NavLink to="/">Dashboard</NavLink>
        <NavLink to="/students" end>Students</NavLink>
        <NavLink to="/classrooms">Classrooms</NavLink>
        <NavLink to="/gradebook">Gradebook</NavLink>
        <NavLink to="/students/new">Create Student</NavLink>
        <NavLink to="/students/search">Search</NavLink>
        <NavLink to="/api-status">API Status</NavLink>
      </div>
    </nav>
  );
}
