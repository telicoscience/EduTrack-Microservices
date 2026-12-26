import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { useAuth } from "../context/useAuth";
import { getAnalyticsOverview, getStudentProgressTrends } from "../api/AnalyticsApi";
import { getClassrooms } from "../api/ClassroomsApi";

function formatNumber(value) {
  if (value === null || value === undefined) return "—";
  return Number(value).toFixed(2);
}

function formatPercent(value) {
  if (value === null || value === undefined) return "—";
  return `${Number(value).toFixed(1)}%`;
}

function TrendBadge({ direction }) {
  const cls =
    direction === "IMPROVING"
      ? "badge badge-good"
      : direction === "DECLINING"
        ? "badge badge-warn"
        : "badge";
  return <span className={cls}>{direction || "BASELINE"}</span>;
}

function QualityBadge({ status }) {
  const cls =
    status === "GOOD"
      ? "badge badge-good"
      : status === "INSUFFICIENT_DATA"
        ? "badge badge-muted"
        : "badge badge-warn";
  return <span className={cls}>{status || "INSUFFICIENT_DATA"}</span>;
}

function DistributionBar({ label, count, total, tone }) {
  const pct = total > 0 ? Math.round((count / total) * 100) : 0;
  return (
    <div className="analytics-bar-row">
      <div className="analytics-bar-header">
        <span>{label}</span>
        <strong>{count} ({pct}%)</strong>
      </div>
      <div className="analytics-bar-track" role="progressbar" aria-label={label} aria-valuenow={pct} aria-valuemin={0} aria-valuemax={100}>
        <div className={`analytics-bar-fill analytics-bar-${tone}`} style={{ width: `${pct}%` }} />
      </div>
    </div>
  );
}

export default function AnalyticsPage() {
  const { user } = useAuth();
  const isStaff = user?.role === "MANAGER" || user?.role === "TEACHER";
  const isStudentOrGuardian = user?.role === "STUDENT" || user?.role === "GUARDIAN";

  const [classrooms, setClassrooms] = useState([]);
  const [classroomId, setClassroomId] = useState("");
  const [subjectId, setSubjectId] = useState("");
  const [academicPeriodId, setAcademicPeriodId] = useState("");
  const [publishedOnly, setPublishedOnly] = useState(false);
  const [studentIdInput, setStudentIdInput] = useState(user?.linkedEntityId ? String(user.linkedEntityId) : "");

  const [overview, setOverview] = useState(null);
  const [studentTrend, setStudentTrend] = useState(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState("");
  const [reloadKey, setReloadKey] = useState(0);

  useEffect(() => {
    if (!isStaff) return;
    const controller = new AbortController();
    getClassrooms(controller.signal).then(setClassrooms).catch(() => {});
    return () => controller.abort();
  }, [isStaff]);

  useEffect(() => {
    if (!user) return;
    if (!isStaff && (!isStudentOrGuardian || !studentIdInput)) return;

    const controller = new AbortController();
    const requestPromise = isStaff
      ? getAnalyticsOverview({ classroomId, subjectId, academicPeriodId, publishedOnly }, controller.signal)
      : getStudentProgressTrends(studentIdInput, { subjectId, publishedOnly: true }, controller.signal);

    Promise.resolve()
      .then(() => {
        if (!controller.signal.aborted) {
          setLoading(true);
          setError("");
        }
        return requestPromise;
      })
      .then((data) => {
        if (controller.signal.aborted) return;
        if (isStaff) {
          setOverview(data);
          setStudentTrend(null);
        } else {
          setStudentTrend(data);
          setOverview(null);
        }
      })
      .catch((err) => {
        if (controller.signal.aborted) return;
        setError(err.message || "Could not load learning analytics.");
      })
      .finally(() => {
        if (!controller.signal.aborted) {
          setLoading(false);
        }
      });

    return () => controller.abort();
  }, [user, isStaff, isStudentOrGuardian, classroomId, subjectId, academicPeriodId, publishedOnly, studentIdInput, reloadKey]);

  const loadAnalytics = () => setReloadKey((k) => k + 1);

  if (!user) {
    return (
      <section>
        <h1>Learning Analytics</h1>
        <p className="hint">Sign in to view authorized descriptive performance indicators, progress trends, and data quality checks.</p>
        <p style={{ marginTop: 16 }}>
          <Link className="button" to="/login">Sign in</Link>
        </p>
      </section>
    );
  }

  const activeDataQuality = overview?.dataQuality ?? studentTrend?.dataQuality;
  const activePeriodTrends = overview?.periodTrends ?? studentTrend?.periodTrends ?? [];
  const activeSubjects = overview?.subjectBreakdown ?? studentTrend?.subjectBreakdown ?? [];

  return (
    <section>
      <div className="page-header">
        <div>
          <h1>Learning Analytics</h1>
          <p>
            Descriptive indicators, progress trends, and data quality checks scoped to{" "}
            <span className="badge">{user.role}</span>. Missing grades (null) are excluded from averages and tracked separately from 0.00.
          </p>
        </div>
        <button type="button" className="button secondary" disabled={loading} onClick={loadAnalytics}>
          {loading ? "Refreshing…" : "Refresh"}
        </button>
      </div>

      <form
        className="card analytics-filters"
        onSubmit={(e) => {
          e.preventDefault();
          loadAnalytics();
        }}
      >
        <div className="form-grid">
          {isStaff ? (
            <>
              <label>
                Classroom
                <select value={classroomId} onChange={(e) => setClassroomId(e.target.value)}>
                  <option value="">All authorized classrooms</option>
                  {classrooms.map((c) => (
                    <option key={c.id} value={c.id}>
                      #{c.id} — {c.gradeLevel} {c.name} ({c.schoolYear})
                    </option>
                  ))}
                </select>
              </label>
              <label>
                Academic Period ID (optional)
                <input
                  type="number"
                  min="1"
                  placeholder="All periods"
                  value={academicPeriodId}
                  onChange={(e) => setAcademicPeriodId(e.target.value)}
                />
              </label>
              <label>
                Subject ID (optional)
                <input
                  type="number"
                  min="1"
                  placeholder="All subjects"
                  value={subjectId}
                  onChange={(e) => setSubjectId(e.target.value)}
                />
              </label>
              <label className="checkbox-label">
                <input
                  type="checkbox"
                  checked={publishedOnly}
                  onChange={(e) => setPublishedOnly(e.target.checked)}
                />
                Published grades only
              </label>
            </>
          ) : (
            <>
              <label>
                Authorized Student ID
                <input
                  type="number"
                  min="1"
                  value={studentIdInput}
                  onChange={(e) => setStudentIdInput(e.target.value)}
                  placeholder="Enter your student or dependent ID"
                />
              </label>
              <label>
                Subject ID (optional)
                <input
                  type="number"
                  min="1"
                  placeholder="All subjects"
                  value={subjectId}
                  onChange={(e) => setSubjectId(e.target.value)}
                />
              </label>
            </>
          )}
        </div>
        <button type="submit" className="button" disabled={loading}>Apply filters</button>
      </form>

      {error && (
        <div role="alert" className="load-error error">
          {error}
        </div>
      )}

      {overview && (
        <>
          <div className="analytics-kpi-grid">
            <article className="card">
              <h2>Mean Score</h2>
              <p className="metric">{formatNumber(overview.meanScore)}</p>
              <p>Median: {formatNumber(overview.medianScore)} · Range: {formatNumber(overview.minScore)}–{formatNumber(overview.maxScore)}</p>
            </article>
            <article className="card">
              <h2>Passing Rate</h2>
              <p className="metric">{formatPercent(overview.distribution?.passingRatePercent)}</p>
              <p>Policy threshold: ≥ {formatNumber(overview.passingThreshold)}</p>
            </article>
            <article className="card">
              <h2>Graded Records</h2>
              <p className="metric">{overview.gradedCount}</p>
              <p>Missing (null): {overview.missingCount} · Explicit 0.00: {overview.zeroCount}</p>
            </article>
            <article className="card">
              <h2>Coverage</h2>
              <p className="metric">{overview.distinctStudents}</p>
              <p>Students across {overview.distinctClassrooms} classroom(s) and {overview.distinctSubjects} subject(s)</p>
            </article>
          </div>

          <section className="card" style={{ marginBottom: 24 }}>
            <h2>Performance Distribution (Policy Thresholds)</h2>
            <DistributionBar
              label={`At or above passing (≥ ${formatNumber(overview.passingThreshold)})`}
              count={overview.distribution?.abovePassingCount ?? 0}
              total={overview.gradedCount}
              tone="good"
            />
            <DistributionBar
              label={`Recovery range (${formatNumber(overview.recoveryThreshold)} – ${formatNumber(overview.passingThreshold)})`}
              count={overview.distribution?.recoveryRangeCount ?? 0}
              total={overview.gradedCount}
              tone="mid"
            />
            <DistributionBar
              label={`Below recovery (< ${formatNumber(overview.recoveryThreshold)})`}
              count={overview.distribution?.belowRecoveryCount ?? 0}
              total={overview.gradedCount}
              tone="low"
            />
          </section>
        </>
      )}

      {studentTrend && (
        <div className="analytics-kpi-grid">
          <article className="card">
            <h2>Overall Mean (Published)</h2>
            <p className="metric">{formatNumber(studentTrend.overallMeanScore)}</p>
            <p>Median: {formatNumber(studentTrend.overallMedianScore)}</p>
          </article>
          <article className="card">
            <h2>Progress Direction</h2>
            <p style={{ marginTop: 12 }}>
              <TrendBadge direction={studentTrend.overallTrendDirection} />
            </p>
            <p>Policy passing threshold: ≥ {formatNumber(studentTrend.passingThreshold)}</p>
          </article>
        </div>
      )}

      {activePeriodTrends.length > 0 && (
        <section style={{ marginBottom: 24 }}>
          <h2>Progress Trends by Academic Period</h2>
          <div className="table-container">
            <table className="students-table">
              <thead>
                <tr>
                  <th>Period ID</th>
                  <th>Graded</th>
                  <th>Missing</th>
                  <th>Mean Score</th>
                  <th>Passing Rate</th>
                  <th>Delta</th>
                  <th>Trend</th>
                </tr>
              </thead>
              <tbody>
                {activePeriodTrends.map((p) => (
                  <tr key={p.academicPeriodId}>
                    <td>#{p.academicPeriodId}</td>
                    <td>{p.gradedCount}</td>
                    <td>{p.missingCount}</td>
                    <td>{formatNumber(p.meanScore)}</td>
                    <td>{formatPercent(p.passingRatePercent)}</td>
                    <td>{p.deltaFromPreviousPeriod === null ? "—" : `${Number(p.deltaFromPreviousPeriod) > 0 ? "+" : ""}${formatNumber(p.deltaFromPreviousPeriod)}`}</td>
                    <td><TrendBadge direction={p.trendDirection} /></td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </section>
      )}

      {activeSubjects.length > 0 && (
        <section style={{ marginBottom: 24 }}>
          <h2>Performance by Subject</h2>
          <div className="table-container">
            <table className="students-table">
              <thead>
                <tr>
                  <th>Subject ID</th>
                  <th>Graded</th>
                  <th>Missing</th>
                  <th>Zero (0.00)</th>
                  <th>Mean</th>
                  <th>Median</th>
                  <th>Min / Max</th>
                  <th>Passing Rate</th>
                </tr>
              </thead>
              <tbody>
                {activeSubjects.map((s) => (
                  <tr key={s.subjectId}>
                    <td>#{s.subjectId}</td>
                    <td>{s.gradedCount}</td>
                    <td>{s.missingCount}</td>
                    <td>{s.zeroCount}</td>
                    <td>{formatNumber(s.meanScore)}</td>
                    <td>{formatNumber(s.medianScore)}</td>
                    <td>{formatNumber(s.minScore)} / {formatNumber(s.maxScore)}</td>
                    <td>{formatPercent(s.passingRatePercent)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </section>
      )}

      {activeDataQuality && (
        <section className="card">
          <div className="page-header" style={{ marginBottom: 12 }}>
            <h2>Data Quality Checks</h2>
            <QualityBadge status={activeDataQuality.qualityStatus} />
          </div>
          <p>
            Completeness: <strong>{formatPercent(activeDataQuality.completenessRatePercent)}</strong> ·
            Publication rate: <strong>{formatPercent(activeDataQuality.publicationRatePercent)}</strong> ·
            Missing (null): <strong>{activeDataQuality.missingScoreCount}</strong> ·
            Drafts: <strong>{activeDataQuality.unpublishedDraftCount}</strong> ·
            Explicit zeros: <strong>{activeDataQuality.zeroScoreCount}</strong>
          </p>
          {activeDataQuality.warnings?.length > 0 ? (
            <ul className="analytics-warnings">
              {activeDataQuality.warnings.map((w, idx) => (
                <li key={idx}>{w}</li>
              ))}
            </ul>
          ) : (
            <p className="success">All data quality checks passed with no warnings.</p>
          )}
        </section>
      )}
    </section>
  );
}
