import { Link, useLocation } from "react-router-dom";
import { getTeachers } from "../api/AcademicApi";
import useResource from "../hooks/useResource";

export default function TeachersPage() {
  const { state } = useLocation();
  const { data, error, loading, refresh } = useResource(getTeachers);
  const created = data?.find(teacher => teacher.id === state?.createdTeacherId);

  return (
    <section>
      <div className="page-header">
        <div>
          <h1>Teachers</h1>
          <p>Assign active teachers by name and employee code in Classroom Details.</p>
        </div>
        <div className="actions">
          <button className="button secondary" disabled={loading} onClick={refresh}>Refresh</button>
          <Link className="button" to="/teachers/new">Add Teacher</Link>
        </div>
      </div>
      {created && <p role="status" className="success">{created.name} registered. Teacher ID {created.id}.</p>}
      {loading && <p role="status">Loading teachers…</p>}
      {error && <p className="error" role="alert">{error}</p>}
      {data?.length === 0 && <p>No teachers registered yet.</p>}
      {data?.length > 0 && (
        <div className="table-container" role="region" aria-label="Teacher directory" tabIndex={0}>
          <table className="students-table">
            <thead>
              <tr>
                <th>Name</th><th>Teacher ID</th><th>Employee code</th>
                <th>Email</th><th>Specialization</th><th>Status</th>
              </tr>
            </thead>
            <tbody>
              {data.map(teacher => (
                <tr key={teacher.id}>
                  <td>{teacher.name}</td><td>{teacher.id}</td><td>{teacher.employeeCode}</td>
                  <td>{teacher.email}</td><td>{teacher.specialization || "—"}</td>
                  <td>{teacher.active ? "Active" : "Inactive"}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </section>
  );
}
