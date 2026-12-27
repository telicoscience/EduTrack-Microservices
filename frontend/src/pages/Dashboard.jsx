import OrbitHeader from "../components/OrbitHeader";
import { getTeachers } from "../api/AcademicApi";
import Portal from "./Portal";
import { Link } from "react-router-dom";
import { getStudents } from "../api/StudentsApi";
import { getClassrooms } from "../api/ClassroomsApi";

import useResource from "../hooks/useResource";
import { useAuth } from "../context/useAuth";

function Summary({ title, path, load }) {
  const { data, loading, error } = useResource(load);
  return (
    <li>
      <Link className="orbit-row" to={path}>
        <span className="orbit-icon" aria-hidden="true">{title.slice(0, 2)}</span>
        <span className="orbit-copy">
          <strong>{title}</strong>
          <small role="status">{loading ? "Checking…" : error ? "API unavailable" : "API online"}</small>
        </span>
        <strong className="orbit-score">{data?.length ?? "—"} →</strong>
      </Link>
    </li>
  );
}

function ManagerHome() {
  return (
    <section>
      <OrbitHeader role="School manager" title="Dashboard"
        subtitle="Manage your school’s people, classes and academic calendar." />
      <div className="school-overview">
        <section>
          <h2>School overview</h2>
          <ul className="orbit-list">
            <Summary title="Students" path="/students" load={getStudents} />
            <Summary title="Classrooms" path="/classrooms" load={getClassrooms} />
            <Summary title="Teachers" path="/teachers" load={getTeachers} />
          </ul>
        </section>
        <section>
          <h2>Quick actions</h2>
          <div className="school-shortcuts">
            <Link className="button" to="/students/new">Create Student</Link>
            <Link className="button secondary" to="/classrooms/new">Create Classroom</Link>
            <Link className="button secondary" to="/teachers/new">Add Teacher</Link>
            <Link className="button secondary" to="/students/search">Search Students</Link>
            <Link className="button secondary" to="/calendar">Open Calendar</Link>
          </div>
        </section>
      </div>
    </section>
  );
}

function SignedOutHome() {
  return (
    <section className="access-layout">
      <OrbitHeader title="Welcome to EduTrack" role="School portal"
        subtitle="Your classes, grades and school records in one place." />
      <div className="access-form">
        <h2>Your school workspace</h2>
        <p>Manage school records, teach a class or check published results with your school account.</p>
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
