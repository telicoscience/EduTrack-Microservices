import { studentUrl, classroomUrl } from "../api/client";
import { getStudents } from "../api/StudentsApi";
import { getClassrooms } from "../api/ClassroomsApi";
import useResource from "../hooks/useResource";

function ServiceStatus({ name, url, load }) {
  const { loading, error, refresh } = useResource(load);
  return (
    <section className="card">
      <h2>{name}</h2>
      <code>{url}</code>
      <p role="status" className={error ? "error" : "success"}>
        {loading ? "Checking…" : error || "Online"}
      </p>
      <button className="button secondary" disabled={loading} onClick={refresh}>Check again</button>
    </section>
  );
}

export default function ApiStatusPage() {
  return (
    <section>
      <h1>API Status</h1>
      <div className="dashboard-grid">
        <ServiceStatus name="Student Service" url={studentUrl} load={getStudents} />
        <ServiceStatus name="Classroom Service" url={classroomUrl} load={getClassrooms} />
      </div>
    </section>
  );
}
