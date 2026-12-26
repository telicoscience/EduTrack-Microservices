import { useMemo, useState } from "react";
import { Link, useParams } from "react-router-dom";
import { getClassroomById } from "../api/ClassroomsApi";
import { getStudents } from "../api/StudentsApi";
import {
  assign, createPeriod, createSubject, enroll, getActiveTeachers, getAssignments, getPeriods, getRoster, getSubjects, withdraw,
} from "../api/AcademicApi";
import useResource from "../hooks/useResource";

function AcademicForm({ action, save, refresh, disabled, children }) {
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [message, setMessage] = useState("");

  async function submit(event) {
    event.preventDefault();
    const form = event.currentTarget;
    const values = Object.fromEntries(new FormData(form));
    setBusy(true);
    setError("");
    setMessage("");
    try {
      await save(values);
      form.reset();
      setMessage("Saved.");
      refresh();
    } catch (error) {
      setError(error.message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <form onSubmit={submit} onChange={() => setMessage("")}>
      <fieldset className="academic-fields" disabled={busy || disabled}>
        {children}
        <button className="button">{busy ? "Saving…" : action}</button>
      </fieldset>
      {message && <p className="success" role="status">{message}</p>}
      {error && <p className="error" role="alert">{error}</p>}
    </form>
  );
}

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
    (!p.schoolCode || !classroom.schoolCode || p.schoolCode === classroom.schoolCode));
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
      <details>
        <summary>Add a subject or academic period</summary>
        <p>Subjects are shared. New periods belong to the {schoolYear} school year.</p>
        <AcademicForm action="Add subject" save={createSubject} refresh={subjects.refresh}>
          <label>Subject name<input name="name" maxLength="120" required /></label>
          <label>Code<input name="code" maxLength="32" required /></label>
        </AcademicForm>
        <AcademicForm action="Add period" save={values => createPeriod({ ...values, schoolYear, schoolCode: classroom.schoolCode })} refresh={periods.refresh}>
          <label>Period name<input name="name" maxLength="80" required /></label>
          <label>Period code<input name="code" maxLength="32" required /></label>
          <label>Type<select name="periodType">
            {["ANNUAL", "SEMESTER", "TRIMESTER", "BIMESTER"].map(type => <option key={type}>{type}</option>)}
          </select></label>
          <label>Start date<input name="startDate" type="date" required /></label>
          <label>End date<input name="endDate" type="date" required /></label>
        </AcademicForm>
      </details>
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
