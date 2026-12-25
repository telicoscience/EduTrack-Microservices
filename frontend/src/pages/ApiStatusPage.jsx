import {
  gatewayUrl,
  studentUrl,
  classroomUrl,
  activityUrl,
  gradeUrl,
  identityUrl,
  notificationUrl,
} from "../api/client";
import { getStudents } from "../api/StudentsApi";
import { getClassrooms } from "../api/ClassroomsApi";
import { getActivities } from "../api/ActivitiesApi";
import { getGrades } from "../api/GradesApi";
import { checkIdentityHealth } from "../api/AuthApi";
import { checkGatewayHealth, getNotifications } from "../api/NotificationsApi";
import useResource from "../hooks/useResource";

function ServiceStatus({ name, url, load }) {
  const { loading, error, refresh } = useResource(load);
  return (
    <section className="card">
      <h2>{name}</h2>
      <code>{url}</code>
      <p role="status" className={error ? "error" : "success"}>
        {loading ? "Checking…" : error || "Online"}
      </p>
      <button className="button secondary" disabled={loading} onClick={refresh}>Check again</button>
    </section>
  );
}

export default function ApiStatusPage() {
  return (
    <section>
      <h1>API Status</h1>
      <div className="dashboard-grid">
        <ServiceStatus name="API Gateway" url={gatewayUrl} load={checkGatewayHealth} />
        <ServiceStatus name="Identity Service" url={identityUrl} load={checkIdentityHealth} />
        <ServiceStatus name="Student Service" url={studentUrl} load={getStudents} />
        <ServiceStatus name="Classroom Service" url={classroomUrl} load={getClassrooms} />
        <ServiceStatus name="Activity Service" url={activityUrl} load={getActivities} />
        <ServiceStatus name="Grade Service" url={gradeUrl} load={getGrades} />
        <ServiceStatus name="Notification Service" url={notificationUrl} load={getNotifications} />
      </div>
    </section>
  );
}
