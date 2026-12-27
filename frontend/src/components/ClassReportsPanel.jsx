import { useEffect, useState } from "react";
import { downloadDiaryReport, getDiaryReportPreview } from "../api/ReportsApi.js";

export default function ClassReportsPanel({
  assignment,
  activeContext,
  studentsLookup,
}) {
  const [includeDraftJournals, setIncludeDraftJournals] = useState(false);
  const [report, setReport] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [reloadKey, setReloadKey] = useState(0);

  // Flow F08 intentional preview verification before export
  const [previewVerified, setPreviewVerified] = useState(false);
  const [exporting, setExporting] = useState(false);
  const [feedback, setFeedback] = useState({ message: "", error: "" });

  useEffect(() => {
    const controller = new AbortController();
    Promise.resolve()
      .then(() => {
        if (!controller.signal.aborted) {
          setLoading(true);
          setError("");
          setPreviewVerified(false);
        }
        return getDiaryReportPreview(assignment.id, { includeDraftJournals }, controller.signal);
      })
      .then((data) => {
        if (!controller.signal.aborted) setReport(data);
      })
      .catch((err) => {
        if (!controller.signal.aborted) setError(err.message || "Could not load accessible report preview.");
      })
      .finally(() => {
        if (!controller.signal.aborted) setLoading(false);
      });
    return () => controller.abort();
  }, [assignment.id, includeDraftJournals, reloadKey]);

  async function handleExport(format) {
    setExporting(true);
    setFeedback({ message: "", error: "" });
    try {
      const { blob, filename } = await downloadDiaryReport(assignment.id, format, { includeDraftJournals });
      const url = URL.createObjectURL(blob);
      const link = document.createElement("a");
      link.href = url;
      link.download = filename;
      document.body.appendChild(link);
      link.click();
      link.remove();
      URL.revokeObjectURL(url);
      setFeedback({ message: `Exported accessible ${format.toUpperCase()} report (${filename}).`, error: "" });
    } catch (err) {
      setFeedback({ message: "", error: err.message || `Could not export ${format.toUpperCase()} report.` });
    } finally {
      setExporting(false);
    }
  }

  return (
    <section aria-label="Accessible attendance and class diary reports">
      <div className="page-header no-print" style={{ marginBottom: 14 }}>
        <div>
          <h2>Accessible Attendance &amp; Diary Report — {activeContext.subjectLabel}</h2>
          <p className="hint" style={{ margin: 0 }}>
            Verify the preview below before exporting (Flow F08). Reports follow LGPD minimization and exclude student CPFs and guardian personal data.
          </p>
        </div>
        <label style={{ display: "flex", alignItems: "center", gap: 8 }}>
          <input
            type="checkbox"
            checked={includeDraftJournals}
            onChange={(e) => setIncludeDraftJournals(e.target.checked)}
          />
          <span>Include unconfirmed DRAFT lessons</span>
        </label>
      </div>

      {loading && <p role="status">Building report preview…</p>}
      {error && (
        <div className="error load-error" role="alert">
          <span>{error}</span>
          <button type="button" className="button secondary" onClick={() => setReloadKey((k) => k + 1)}>
            Retry
          </button>
        </div>
      )}

      {!loading && !error && report && (
        <>
          {/* Export Verification & Controls (Flow F08) */}
          <section className="card no-print" style={{ marginBottom: 18, background: "#f8fafc" }} aria-label="Export verification">
            <h3>Step 1: Verify Preview · Step 2: Export</h3>
            <p className="hint" style={{ marginTop: 0 }}>{report.privacyNotice}</p>
            <label style={{ display: "flex", alignItems: "center", gap: 10, marginBottom: 14, fontWeight: 600 }}>
              <input
                type="checkbox"
                checked={previewVerified}
                onChange={(e) => setPreviewVerified(e.target.checked)}
              />
              <span>
                I verified the school, class ({report.classroomLabel}), subject ({report.subjectLabel}), period ({report.academicPeriodCode}) and counts in the preview below
              </span>
            </label>
            <div className="actions">
              <button
                type="button"
                className="button"
                disabled={!previewVerified || exporting}
                onClick={() => handleExport("csv")}
              >
                {exporting ? "Exporting…" : "Export CSV (UTF-8)"}
              </button>
              <button
                type="button"
                className="button secondary"
                disabled={!previewVerified || exporting}
                onClick={() => handleExport("html")}
              >
                Export Accessible HTML
              </button>
              <button
                type="button"
                className="button secondary"
                disabled={!previewVerified}
                onClick={() => window.print()}
              >
                Print / Save PDF
              </button>
            </div>
            {feedback.message && <p className="success" role="status" style={{ marginTop: 10, marginBottom: 0 }}>{feedback.message}</p>}
            {feedback.error && <p className="error" role="alert" style={{ marginTop: 10, marginBottom: 0 }}>{feedback.error}</p>}
          </section>

          {/* Accessible Print-Ready Report Preview */}
          <article className="card report-preview-document" aria-label="Verified report preview">
            <header style={{ borderBottom: "2px solid var(--line)", paddingBottom: 12, marginBottom: 16 }}>
              <h3 style={{ margin: "0 0 6px" }}>
                Class Attendance &amp; Diary Report — {report.classroomLabel}
              </h3>
              <p style={{ margin: "0 0 4px" }}>
                <strong>Subject:</strong> {report.subjectLabel} · <strong>Period:</strong> {report.academicPeriodCode} ({report.periodStartDate} to {report.periodEndDate})
              </p>
              <p style={{ margin: "0 0 4px" }}>
                <strong>Teacher:</strong> {report.teacherName} · <strong>Diary Status:</strong>{" "}
                <span className="badge">{report.diaryStatus}</span>
              </p>
              <p className="hint" style={{ margin: 0 }}>
                Minimum attendance: <strong>{report.minimumAttendancePercentage}%</strong> ({report.denominatorUnit}) ·{" "}
                Sessions: <strong>{report.totalAttendanceSessions}</strong> ({report.totalRecordedPeriods} periods) ·{" "}
                Recorded lessons: <strong>{report.totalRecordedLessons}</strong>
              </p>
            </header>

            <h4>Attendance Summary ({report.attendanceStudents.length} students)</h4>
            {report.attendanceStudents.length === 0 ? (
              <p>No students enrolled for this period.</p>
            ) : (
              <div className="table-container" style={{ marginBottom: 20 }}>
                <table className="students-table">
                  <caption className="sr-only">Student attendance summary by recorded teaching periods</caption>
                  <thead>
                    <tr>
                      <th scope="col">Student</th>
                      <th scope="col">Recorded</th>
                      <th scope="col">Present</th>
                      <th scope="col">Absent</th>
                      <th scope="col">Excused</th>
                      <th scope="col">Rate</th>
                      <th scope="col">Threshold Status</th>
                    </tr>
                  </thead>
                  <tbody>
                    {report.attendanceStudents.map((row) => {
                      const st = studentsLookup[row.studentId];
                      return (
                        <tr key={row.studentId}>
                          <td><strong>{st ? st.name : `Student #${row.studentId}`}</strong></td>
                          <td>{row.totalRecordedPeriods}</td>
                          <td>{row.presentPeriods}</td>
                          <td>{row.absentPeriods}</td>
                          <td>{row.excusedPeriods}</td>
                          <td>{row.attendancePercentage != null ? `${Number(row.attendancePercentage).toFixed(1)}%` : "—"}</td>
                          <td>
                            {row.belowThreshold ? (
                              <span className="badge badge-danger">{row.thresholdReason}</span>
                            ) : (
                              <span className="badge badge-good">Regular</span>
                            )}
                          </td>
                        </tr>
                      );
                    })}
                  </tbody>
                </table>
              </div>
            )}

            <h4>Lesson Journal Entries ({report.lessonJournals.length})</h4>
            {report.lessonJournals.length === 0 ? (
              <p>No recorded lesson journal entries included in this report.</p>
            ) : (
              <div className="table-container">
                <table className="students-table">
                  <caption className="sr-only">Chronological lesson journal entries</caption>
                  <thead>
                    <tr>
                      <th scope="col">Date</th>
                      <th scope="col">Periods</th>
                      <th scope="col">Status</th>
                      <th scope="col">Topic &amp; Summary</th>
                      <th scope="col">BNCC</th>
                    </tr>
                  </thead>
                  <tbody>
                    {report.lessonJournals.map((entry) => (
                      <tr key={entry.id}>
                        <td><strong>{entry.lessonDate}</strong></td>
                        <td>{entry.teachingPeriods}</td>
                        <td><span className="badge">{entry.status}</span></td>
                        <td>
                          <strong>{entry.topic}</strong>
                          <div className="hint">{entry.contentSummary}</div>
                        </td>
                        <td>{entry.bnccCodes || "—"}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </article>
        </>
      )}
    </section>
  );
}
