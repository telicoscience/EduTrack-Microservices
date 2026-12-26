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

export default function Dashboard() {
  const { user } = useAuth();
  const isManager = user?.role === "MANAGER";

  return (
    <section>
      <h1>Dashboard</h1>
      <p>Manage student records and classrooms. Use sample data only.</p>
      <div className="dashboard-grid">
        <Summary title="Students" path="/students" load={getStudents} />
        <Summary title="Classrooms" path="/classrooms" load={getClassrooms} />
      </div>
      <h2>Quick Actions</h2>
      <div className="actions">
        {isManager && <Link className="button" to="/students/new">Create Student</Link>}
        {isManager && <Link className="button" to="/classrooms/new">Create Classroom</Link>}
        <Link className="button secondary" to="/gradebook">Gradebook</Link>
        <Link className="button secondary" to="/analytics">Learning Analytics</Link>
        {isManager && <Link className="button secondary" to="/students/search">Search Students</Link>}
      </div>
    </section>
  );
}
