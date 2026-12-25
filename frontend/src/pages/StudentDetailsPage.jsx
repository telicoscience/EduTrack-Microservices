import { Link, useParams } from "react-router-dom";
import { getStudentById } from "../api/StudentsApi";
import useResource from "../hooks/useResource";
import { useAuth } from "../context/useAuth";

export default function StudentDetailsPage() {
  const { id } = useParams();
  const { user } = useAuth();
  const isManager = user?.role === "MANAGER";
  const { data: student, loading, error } = useResource(getStudentById, id);

  return (
    <section>
      <Link className="back-link" to="/students">← Back to Students</Link>
      <div className="page-header">
        <h1>{student?.name ?? "Student Details"}</h1>
        {student && isManager && <Link className="button" to={`/students/${id}/edit`}>Edit Student</Link>}
      </div>
      {loading && <p role="status">Loading…</p>}
      {error && <p className="error" role="alert">{error}</p>}
      {student && (
        <dl className="details-card">
          <dt>ID</dt><dd>{student.id}</dd>
          <dt>Registration</dt><dd>{student.registration ?? "—"}</dd>
          <dt>Status</dt><dd>{student.status ?? "—"}</dd>
          <dt>Grade</dt><dd>{student.grade ?? "—"}</dd>
          <dt>Class Group</dt><dd>{student.classGroup ?? "—"}</dd>
          <dt>Shift</dt><dd>{student.shift ?? "—"}</dd>
          <dt>Average Score</dt><dd>{student.averageScore ?? "—"}</dd>
          <dt>Attendance</dt><dd>{student.attendanceRate == null ? "—" : student.attendanceRate + "%"}</dd>
        </dl>
      )}
    </section>
  );
}
