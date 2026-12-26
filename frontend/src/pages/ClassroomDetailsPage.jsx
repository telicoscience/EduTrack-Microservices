import { useMemo, useState } from "react";
import { Link, useParams } from "react-router-dom";
import { getClassroomById } from "../api/ClassroomsApi";
import { getStudents } from "../api/StudentsApi";
import {
  assign, enroll, getActiveTeachers, getAssignments, getPeriods, getRoster, getSubjects, withdraw,
} from "../api/AcademicApi";
import useResource from "../hooks/useResource";

import AcademicForm from "../components/AcademicForm";

function Roster({ classroom, periodId }) {
  const { id, capacity } = classroom;
  const students = useResource(getStudents);
  const loadRoster = useMemo(() => signal => getRoster(id, periodId, signal), [id, periodId]);
  const roster = useResource(loadRoster);
  const [removing, setRemoving] = useState(null);
  const [error, setError] = useState("");
  const byId = new Map(students.data?.map(item => [item.id, item]));
  const enrolled = new Set(roster.data?.map(item => item.studentId));
  const available = (students.data ?? []).filter(s => !enrolled.has(s.id))
    .sort((a, b) => a.name.localeCompare(b.name));
  const full = capacity != null && enrolled.size >= capacity;

  async function remove(enrollmentId, name) {
    if (!window.confirm(`Withdraw ${name} from ${classroom.grade} ${classroom.name}? Enrollment history will remain.`)) return;
    setError("");
    setRemoving(enrollmentId);
    try {
      await withdraw(enrollmentId);
      roster.refresh();
    } catch (error) {
      setError(error.message);
    } finally {
      setRemoving(null);
    }
  }

  return (
    <section className="academic-block">
      <div className="page-header">
        <h2>Enrollment</h2>
        {roster.data && <p>{enrolled.size}{capacity == null ? "" : ` / ${capacity}`} enrolled</p>}
      </div>
      {(students.loading || roster.loading) && <p role="status">Loading roster…</p>}
      {(error || students.error || roster.error) && (
        <p role="alert" className="error">{error || students.error || roster.error}</p>
      )}
      <AcademicForm action="Enroll student" disabled={!available.length || !roster.data || full || removing !== null}
        save={({ studentId }) => enroll(id, studentId, periodId)} refresh={roster.refresh}>
        <label>Student
          <select name="studentId" required defaultValue="">
            <option value="">{full ? "Classroom full" : "Select a student"}</option>
            {available.map(s => <option key={s.id} value={s.id}>{s.name} · {s.registration || s.id}</option>)}
          </select>
        </label>
      </AcademicForm>
      {roster.data?.length === 0 && <p>No students enrolled.</p>}
      {roster.data?.map(({ id: enrollmentId, studentId, enrollmentDate }) => {
        const student = byId.get(studentId);
        const label = student ? `${student.name} · ${student.registration || studentId}` : `Student #${studentId}`;
        return (
          <div className="academic-row" key={enrollmentId}>
            <Link to={`/students/${studentId}`}>{label}</Link>
            <span>Since {enrollmentDate}</span>
            <button className="delete" disabled={!student || removing !== null}
              aria-label={`Withdraw ${label}`} onClick={() => remove(enrollmentId, label)}>Withdraw</button>
          </div>
        );
      })}
    </section>
  );
}

function TeachingAssignments({ classroom }) {
  const { id, schoolYear } = classroom;
  const teachers = useResource(getActiveTeachers);
  const subjects = useResource(getSubjects);
  const periods = useResource(getPeriods, schoolYear);
  const [periodId, setPeriodId] = useState("");
  const openPeriods = (periods.data ?? []).filter(p => p.status !== "CLOSED" &&
    (!p.schoolCode || p.schoolCode === classroom.schoolCode));
  const assignments = useResource(getAssignments, id);
  const error = subjects.error || periods.error || assignments.error;


  return (
    <section className="academic-block">
      <label>Enrollment period
        <select value={periodId} onChange={event => setPeriodId(event.target.value)}>
          <option value="">Select period</option>
          {openPeriods.map(p => <option key={p.id} value={p.id}>{p.name}</option>)}
        </select>
      </label>
      {periods.data && !openPeriods.length && <p>No open periods for this classroom.</p>}
      {periodId && <Roster key={periodId} classroom={classroom} periodId={periodId} />}
      <h2>Teaching assignments</h2>
      {error && <p className="error" role="alert">{error}</p>}
      {teachers.loading && <p role="status">Loading teachers…</p>}
      {teachers.error && (
        <div className="load-error">
          <p role="alert">{teachers.error}</p>
          <button className="button secondary" onClick={teachers.refresh}>Retry teachers</button>
        </div>
      )}
      {teachers.data?.length === 0 && (
        <p>No active teachers. <Link to="/teachers/new">Add Teacher</Link></p>
      )}
      <AcademicForm action="Assign teacher" refresh={assignments.refresh}
        disabled={!teachers.data?.length || !subjects.data?.length || !openPeriods.length}
        save={values => assign(id, {
          teacherId: Number(values.teacherId), subjectId: Number(values.subjectId), academicPeriodId: Number(values.periodId),
        })}>
        <label>Subject
          <select name="subjectId" defaultValue="" required>
            <option value="">Select subject</option>
            {subjects.data?.map(s => <option key={s.id} value={s.id}>{s.name} · {s.code}</option>)}
          </select>
        </label>
        <label>Academic period
          <select name="periodId" defaultValue="" required>
            <option value="">Select period</option>
            {openPeriods.map(p => <option key={p.id} value={p.id}>{p.name}</option>)}
          </select>
        </label>
        <label>Teacher
          <select name="teacherId" defaultValue="" required>
            <option value="">Select teacher</option>
            {teachers.data?.map(t => (
              <option key={t.id} value={t.id}>{t.name} · {t.employeeCode}</option>
            ))}
          </select>
        </label>
      </AcademicForm>
      {assignments.data?.length === 0 && <p>No teachers assigned.</p>}
      {assignments.data?.map(row => (
        <div className="academic-row" key={row.id}>
          <strong>{row.subjectName}</strong>
          <span>{row.academicPeriodName}</span>
          <span>{row.teacherName} · {row.teacherEmployeeCode}</span>
        </div>
      ))}
      <div className="actions academic-links">
        <Link to={`/subjects?classroomId=${id}`}>Manage subjects</Link>
        <Link to={`/academic-periods?classroomId=${id}`}>Manage academic periods</Link>
      </div>
    </section>
  );
}

export default function ClassroomDetailsPage() {
  const { id } = useParams();
  const { data, loading, error } = useResource(getClassroomById, id);
  return (
    <section>
      <Link className="back-link" to="/classrooms">← Back to Classrooms</Link>
      {loading && <p role="status">Loading classroom…</p>}
      {error && <p className="error" role="alert">{error}</p>}
      {data && (
        <div key={id}>
          <h1>{data.grade} {data.name}</h1>
          <p>{data.shift} · {data.schoolYear}</p>
          {data.schoolYear ? <TeachingAssignments classroom={data} /> :
            <Link to={`/classrooms/${id}/edit`}>Set a school year to assign teachers</Link>}
        </div>
      )}
    </section>
  );
}
