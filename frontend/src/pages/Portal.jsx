import { Link, useSearchParams } from "react-router-dom";
import OrbitHeader from "../components/OrbitHeader";
import useResource from "../hooks/useResource";
import { getMyProfile, getMyDependents } from "../api/StudentsApi";
import { getMyTeachingAssignments, listSubjects, listPeriods } from "../api/AcademicApi";
import { getStudentReportCard } from "../api/GradesApi";

function Results({ resource, empty, children }) {
  if (resource.loading) return <p role="status">Loading…</p>;
  if (resource.error) return <div role="alert">Unable to load this information. <button className="button" onClick={resource.refresh}>Try again</button></div>;
  if (!resource.data?.length) return <p role="status">{empty}</p>;
  return <ul className="orbit-list">{children}</ul>;
}

function Entry({ title, description, to, children }) {
  const Tag = to ? Link : "div";
  return (
    <li>
      <Tag className="orbit-row" to={to}>
        <span aria-hidden="true" className="orbit-icon">{title.slice(0, 2)}</span>
        <span className="orbit-copy"><strong>{title}</strong><small>{description}</small></span>
        {children}
      </Tag>
    </li>
  );
}

function Classes() {
  const classes = useResource(getMyTeachingAssignments);
  return (
    <>
      <OrbitHeader role="Teacher" title="My Classes" subtitle="Choose a class to enter grades or take attendance." />
      <h2>Assigned classes</h2>
      <Results resource={classes} empty="No active classes assigned yet. Contact your school manager.">
        {classes.data?.map(a => {
          const name = [a.classroomGrade, a.classroomName].filter(Boolean).join(" ") || `Class #${a.classroomId}`;
          const title = name + " · " + (a.subjectName || `Subject #${a.subjectId}`);
          const info = [a.schoolCode, a.classroomShift, a.academicPeriodName, a.schoolYear].filter(Boolean).join(" · ");
          return (
            <Entry key={a.id} title={title} description={info}>
              <span className="orbit-actions">
                <Link aria-label={`Attendance for ${title} · ${info}`} to={`/workspace/${a.id}?module=attendance`}>Attendance</Link>
                <Link aria-label={`Grades for ${title} · ${info}`} to={`/workspace/${a.id}?module=grades`}>Grades →</Link>
              </span>
            </Entry>
          );
        })}
      </Results>
    </>
  );
}

async function loadReport(id, signal) {
  const [report, subjects, periods] = await Promise.all([
    getStudentReportCard(id, { publishedOnly: true }, signal),
    listSubjects(signal).catch(() => []),
    listPeriods(signal).catch(() => []),
  ]);
  if (String(report.studentId) !== String(id) || !report.publishedOnly) throw new Error("Unexpected report");
  return report.subjects.map(s => ({
    ...s,
    key: [s.classroomId, s.subjectId, s.academicPeriodId].join("-"),
    name: subjects.find(item => item.id === s.subjectId)?.name || `Subject #${s.subjectId}`,
    period: periods.find(item => item.id === s.academicPeriodId)?.name || `Period #${s.academicPeriodId}`,
    grades: s.grades.filter(g => g.status === "PUBLISHED" && String(g.studentId) === String(id)),
  }));
}

const score = value => value == null ? "Pending" : Number(value).toLocaleString("en-US", { minimumFractionDigits: 1, maximumFractionDigits: 2 });

function AverageMeter({ entry }) {
  const max = entry.grades[0]?.activityMaxScore;
  if (!max || entry.finalAverage == null || entry.finalAverage > max ||
      entry.grades.some(g => g.activityMaxScore !== max)) return null;
  return <meter aria-label={`Average out of ${max}`} max={max} value={entry.finalAverage} />;
}

function Report({ id, name, family }) {
  const report = useResource(loadReport, id);
  const [params] = useSearchParams();
  const key = params.get("entry");
  const subject = report.data?.find(s => s.key === key);
  const home = family ? "/?student=" + id : "/";
  const title = family ? name : "My Grades";
  return (
    <>
      <OrbitHeader role={family ? "Guardian" : "Student"} title={subject?.name ?? title}
        subtitle={subject ? name + " / " + subject.period : family ? "Published results" : name + " / Published results"} />
      {family && <Link to="/">← My Students</Link>}
      {key && <Link className="orbit-back" to={home}>← Back to report card</Link>}
      {subject ? (
        <>
          <div className="page-header"><h2>Activities</h2><strong>Average {score(subject.finalAverage)}</strong></div>
          {subject.recoveryScore != null && <p>Regular average {score(subject.regularAverage)} · Recovery {score(subject.recoveryScore)}</p>}
          <Results resource={{ data: subject.grades }} empty="No published activities yet.">
            {subject.grades.map(g => (
              <Entry key={g.id} title={g.activityTitle || "Activity"} description={[`Weight ${g.activityWeight ?? "—"}`, g.feedback].filter(Boolean).join(" · ")}>
                <strong>{score(g.score)} / {g.activityMaxScore ?? "—"}</strong>
              </Entry>
            ))}
          </Results>
        </>
      ) : (
        <>
          <h2>Subjects</h2>
          {key && report.data && <p role="alert">This subject is unavailable.</p>}
          <Results resource={report} empty="No published results yet.">
            {report.data?.map(s => (
              <Entry key={s.key} title={s.name} description={s.period} to={home + (family ? "&" : "?") + "entry=" + s.key}>
                <AverageMeter entry={s} />
                <strong className="orbit-score">{score(s.finalAverage)} →</strong>
              </Entry>
            ))}
          </Results>
        </>
      )}
    </>
  );
}

async function getReaders(signal) {
  const links = await getMyDependents(signal);
  return links.filter(link => link.status === "ACTIVE");
}

async function getSelf(signal) {
  const profile = await getMyProfile(signal);
  return [{ studentId: profile.id, studentName: profile.name }];
}

function Readers({ family }) {
  const [params] = useSearchParams();
  const users = useResource(family ? getReaders : getSelf);
  const selected = params.get("student");
  const student = users.data?.find(s => !family || String(s.studentId) === selected);
  if (student) return <Report key={student.studentId} id={student.studentId} name={student.studentName} family={family} />;
  return (
    <>
      <OrbitHeader role={family ? "Guardian" : "Student"} title={family ? "My Students" : "My Grades"}
        subtitle={family ? "Choose a student to view their report card." : "Published results"} />
      {family && <h2>Linked students</h2>}
      {family && selected && users.data && <p role="alert">This student is unavailable.</p>}
      <Results resource={users} empty="No active student profile linked. Contact your school manager.">
        {users.data?.map(s => (
          <Entry key={s.studentId} title={s.studentName} description={s.studentRegistration} to={`/?student=${s.studentId}`}>
            <span className="orbit-cta">Report card →</span>
          </Entry>
        ))}
      </Results>
    </>
  );
}

export default function Portal({ role }) {
  return <section className="orbit-portal">{role === "TEACHER" ? <Classes /> : <Readers family={role === "GUARDIAN"} />}</section>;
}
