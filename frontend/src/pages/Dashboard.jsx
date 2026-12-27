import Portal from "./Portal";
import { Link } from "react-router-dom";
import { getStudents } from "../api/StudentsApi";
import { getClassrooms } from "../api/ClassroomsApi";

import useResource from "../hooks/useResource";
import { useAuth } from "../context/useAuth";

function Summary({ title, path, load }) {
  const { data, loading, error } = useResource(load);
  return (
    <section className="card">
      <h2>{title}</h2>
      <p className="metric">{data?.length ?? "—"}</p>
      <p className={error ? "error" : "success"}>
        {loading ? "Checking…" : error ? "API unavailable" : "API online"}
      </p>
      <Link to={path}>View {title} →</Link>
    </section>
  );
}

function ManagerHome() {
  return (
    <section>
      <h1>Dashboard</h1>
      <p>Manage student records, classrooms, teachers, catalogs and institutional analytics. Use sample data only.</p>
      <div className="dashboard-grid">
        <Summary title="Students" path="/students" load={getStudents} />
        <Summary title="Classrooms" path="/classrooms" load={getClassrooms} />
      </div>
      <h2>Quick Actions</h2>
      <div className="actions">
        <Link className="button" to="/students/new">Create Student</Link>
        <Link className="button" to="/classrooms/new">Create Classroom</Link>
        <Link className="button secondary" to="/teachers">Teachers</Link>
        <Link className="button secondary" to="/subjects">Subjects</Link>
        <Link className="button secondary" to="/academic-periods">Academic Periods</Link>
        <Link className="button secondary" to="/gradebook">Gradebook</Link>
        <Link className="button secondary" to="/analytics">Learning Analytics</Link>
        <Link className="button secondary" to="/students/search">Search Students</Link>
      </div>
    </section>
  );
}

function SignedOutHome() {
  return (
    <section>
      <h1>Welcome to EduTrack</h1>
      <p>
        Role-based school management and academic progress platform. Sign in to access your authorized workspace.
      </p>
      <div className="dashboard-grid">
        <section className="card">
          <h2>School Managers</h2>
          <p>Manage students, classrooms, teachers, shared catalogs, enrollments and school analytics.</p>
        </section>
        <section className="card">
          <h2>Teachers, Students &amp; Guardians</h2>
          <p>Open assigned classes and gradebook on the web, or follow published report cards and trends.</p>
        </section>
      </div>
      <div className="actions">
        <Link className="button" to="/login">Sign in to EduTrack</Link>
      </div>
    </section>
  );
}

export default function Dashboard() {
  const { user } = useAuth();

  if (!user) return <SignedOutHome />;
  if (user.role === "MANAGER") return <ManagerHome />;
  if (["TEACHER", "STUDENT", "GUARDIAN"].includes(user.role)) {
    return <Portal key={user.id ?? user.email} role={user.role} />;
  }
  return <SignedOutHome />;
}
