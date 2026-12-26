import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { getStudents } from "../api/StudentsApi";
import { getClassrooms } from "../api/ClassroomsApi";
import { getMyTeachingAssignments, listPeriods, listSubjects } from "../api/AcademicApi";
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

function TeacherHome({ user }) {
  const [assignments, setAssignments] = useState([]);
  const [lookups, setLookups] = useState({ classrooms: {}, subjects: {}, periods: {} });
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [reloadKey, setReloadKey] = useState(0);

  useEffect(() => {
    const controller = new AbortController();
    Promise.resolve()
      .then(() => {
        if (!controller.signal.aborted) {
          setLoading(true);
          setError("");
        }
        return Promise.all([
          getMyTeachingAssignments(controller.signal),
          getClassrooms(controller.signal).catch(() => []),
          listSubjects(controller.signal).catch(() => []),
          listPeriods(controller.signal).catch(() => []),
        ]);
      })
      .then(([mine, classrooms, subjects, periods]) => {
        if (controller.signal.aborted) return;
        setAssignments(mine || []);
        setLookups({
          classrooms: Object.fromEntries((classrooms || []).map((c) => [c.id, c])),
          subjects: Object.fromEntries((subjects || []).map((s) => [s.id, s])),
          periods: Object.fromEntries((periods || []).map((p) => [p.id, p])),
        });
      })
      .catch((err) => {
        if (controller.signal.aborted) return;
        setError(err.message || "Could not load your active teaching assignments.");
      })
      .finally(() => {
        if (!controller.signal.aborted) setLoading(false);
      });

    return () => controller.abort();
  }, [reloadKey]);

  return (
    <section>
      <div className="page-header">
        <div>
          <h1>My Classes</h1>
          <p>
            Signed in as <strong>{user.fullName}</strong>. Open your assigned classes, record grades, and review class analytics.
          </p>
        </div>
        <div className="actions">
          <Link className="button" to="/gradebook">Open Gradebook</Link>
          <Link className="button secondary" to="/analytics">Class Analytics</Link>
        </div>
      </div>

      {loading && <p role="status">Loading your active teaching assignments…</p>}
      {error && (
        <div role="alert" className="error load-error">
          <span>{error}</span>
          <button type="button" className="button secondary" onClick={() => setReloadKey((k) => k + 1)}>
            Retry
          </button>
        </div>
      )}

      {!loading && !error && assignments.length === 0 && (
        <section className="card">
          <h2>No active classes assigned yet</h2>
          <p>
            Ask a school manager to assign your teacher record to a classroom, subject and academic period.
            You can still open <Link to="/gradebook">Gradebook</Link> or <Link to="/analytics">Analytics</Link>.
          </p>
        </section>
      )}

      {!loading && !error && assignments.length > 0 && (
        <div className="dashboard-grid">
          {assignments.map((item) => {
            const cls = lookups.classrooms[item.classroomId];
            const subj = lookups.subjects[item.subjectId];
            const period = lookups.periods[item.academicPeriodId];
            return (
              <article key={item.id} className="card">
                <h2>{subj ? `${subj.name} (${subj.code})` : `Subject #${item.subjectId}`}</h2>
                <p>
                  {cls ? `${cls.grade} · ${cls.name} · ${cls.shift} (${cls.schoolYear})` : `Classroom #${item.classroomId}`}
                  {cls?.schoolCode ? ` · School ${cls.schoolCode}` : ""}
                </p>
                <p>
                  Period: <strong>{period ? `${period.name} (${period.code})` : `#${item.academicPeriodId}`}</strong>
                  {" · "}
                  <span className="badge">{item.status}</span>
                </p>
                <div className="actions">
                  <Link className="button" to={`/workspace/${item.id}?module=grades`}>Open Workspace</Link>
                  <Link className="button secondary" to={`/workspace/${item.id}?module=roster`}>Roster</Link>
                  <Link className="button secondary" to="/gradebook">Gradebook</Link>
                </div>
              </article>
            );
          })}
        </div>
      )}
    </section>
  );
}

function StudentHome({ user }) {
  return (
    <section>
      <h1>My Progress</h1>
      <p>
        Welcome, <strong>{user.fullName}</strong>. View your published report card and progress trends across academic periods.
      </p>
      <div className="dashboard-grid">
        <section className="card">
          <h2>Published Report Card</h2>
          <p>Check published grades, calculated averages and recovery rules for your subjects.</p>
          <Link className="button" to="/gradebook">Open Gradebook</Link>
        </section>
        <section className="card">
          <h2>Progress Trends</h2>
          <p>Track how your published scores evolve across academic periods.</p>
          <Link className="button secondary" to="/analytics">View My Trends</Link>
        </section>
      </div>
    </section>
  );
}

function GuardianHome({ user }) {
  return (
    <section>
      <h1>My Dependents</h1>
      <p>
        Welcome, <strong>{user.fullName}</strong>. Follow published grades and progress trends for your actively linked dependents.
      </p>
      <div className="dashboard-grid">
        <section className="card">
          <h2>Dependent Report Cards</h2>
          <p>Access read-only published report cards for students actively linked to your guardian account.</p>
          <Link className="button" to="/gradebook">Open Gradebook</Link>
        </section>
        <section className="card">
          <h2>Dependent Progress Trends</h2>
          <p>Review published performance trends across academic periods.</p>
          <Link className="button secondary" to="/analytics">View Progress Trends</Link>
        </section>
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
  if (user.role === "TEACHER") return <TeacherHome user={user} />;
  if (user.role === "STUDENT") return <StudentHome user={user} />;
  if (user.role === "GUARDIAN") return <GuardianHome user={user} />;
  return <SignedOutHome />;
}
