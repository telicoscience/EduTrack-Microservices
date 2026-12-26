import { Link, useSearchParams } from "react-router-dom";
import { createPeriod, createSubject, listPeriods, listSubjects } from "../api/AcademicApi";
import { getClassroomById } from "../api/ClassroomsApi";
import AcademicForm from "../components/AcademicForm";
import useResource from "../hooks/useResource";

function PeriodFields({ classroom }) {
  return (
    <>
      <label>School year
        <input type="number" name="schoolYear" required min="2000" max="2100"
          defaultValue={classroom?.schoolYear ?? new Date().getFullYear()} readOnly={!!classroom} />
      </label>
      <label>School code
        <input name="schoolCode" maxLength="64" placeholder="All schools"
          defaultValue={classroom?.schoolCode ?? ""} readOnly={!!classroom} />
      </label>
      <label>Type
        <select name="periodType">
          {["ANNUAL", "SEMESTER", "TRIMESTER", "BIMESTER"].map(type => <option key={type}>{type}</option>)}
        </select>
      </label>
      <label>Start date<input name="startDate" type="date" required /></label>
      <label>End date<input name="endDate" type="date" required /></label>
    </>
  );
}

export default function AcademicCatalogPage({ periods = false }) {
  const [params] = useSearchParams();
  const id = params.get("classroomId");
  const context = useResource(id ? getClassroomById : null, id);
  const classroom = context.data;
  const { data, error, loading, refresh } = useResource(periods ? listPeriods : listSubjects);
  const title = periods ? "Academic Periods" : "Subjects";
  const rows = periods && classroom ? data?.filter(p => p.schoolYear === classroom.schoolYear &&
    (!p.schoolCode || p.schoolCode === classroom.schoolCode)) : data;

  function save(values) {
    const fields = { ...values, name: values.name.trim(), code: values.code.trim() };
    return periods ? createPeriod({ ...fields, schoolYear: Number(values.schoolYear),
      schoolCode: values.schoolCode.trim() || null }) : createSubject(fields);
  }

  if (context.loading) return <p role="status">Loading classroom…</p>;
  if (context.error) return <p role="alert" className="error">{context.error}</p>;

  return (
    <section>
      {classroom && <Link className="back-link" to={`/classrooms/${classroom.id}`}>
        ← Back to {classroom.name} · {classroom.schoolYear}
      </Link>}
      <div className="page-header">
        <div>
          <h1>{title}</h1>
          <p>{periods ? "New periods start as planned. Closed periods are read-only." :
            "Subjects are shared across classrooms."}</p>
        </div>
        <button className="button secondary" onClick={refresh} disabled={loading}>Refresh</button>
      </div>
      <div className="card catalog-form">
        <h2>{periods ? "New academic period" : "New subject"}</h2>
        <AcademicForm key={id} action={periods ? "Add period" : "Add subject"} save={save} refresh={refresh}>
          <label>Name<input name="name" maxLength="120" required pattern=".*\S.*" /></label>
          <label>Code<input name="code" maxLength="32" required pattern=".*\S.*" /></label>
          {periods && <PeriodFields classroom={classroom} />}
        </AcademicForm>
      </div>
      {loading && <p role="status">Loading…</p>}
      {error && <p className="error" role="alert">{error}</p>}
      {rows?.length === 0 && <p>No {title.toLowerCase()} found.</p>}
      {rows?.length > 0 && (
        <div className="table-container" role="region" aria-label={title} tabIndex={0}>
          <table className="students-table">
            <thead>
              <tr>
                <th>Name</th><th>Code</th>
                {periods && <><th>School</th><th>Year</th><th>Type</th><th>Start</th><th>End</th></>}
                <th>Status</th>
              </tr>
            </thead>
            <tbody>
              {rows.map(row => (
                <tr key={row.id}>
                  <td>{row.name}</td><td>{row.code}</td>
                  {periods && <><td>{row.schoolCode || "All schools"}</td><td>{row.schoolYear}</td>
                    <td>{row.periodType}</td><td>{row.startDate}</td><td>{row.endDate}</td></>}
                  <td>{periods ? row.status : (row.active ? "Active" : "Inactive")}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </section>
  );
}
