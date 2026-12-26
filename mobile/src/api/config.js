const DEFAULT_PORTS = {
  gateway: 8080,
  student: 8081,
  classroom: 8082,
  activity: 8083,
  grade: 8084,
  identity: 8085,
  notification: 8086,
};

function readEnv(key) {
  if (typeof process !== "undefined" && process.env && process.env[key]) {
    return process.env[key].trim();
  }
  return "";
}

function stripTrailingSlashes(url) {
  return url.replace(/\/+$/, "");
}

let customApiHost = readEnv("EXPO_PUBLIC_API_HOST") || "localhost";
let customGatewayUrl = readEnv("EXPO_PUBLIC_API_GATEWAY_URL")
  ? stripTrailingSlashes(readEnv("EXPO_PUBLIC_API_GATEWAY_URL"))
  : "";

export function getApiHost() {
  return customApiHost;
}

export function setApiHost(nextHost) {
  const cleaned = (nextHost || "").trim().replace(/^https?:\/\//i, "").replace(/\/+$/, "");
  customApiHost = cleaned || "localhost";
  return customApiHost;
}

export function setGatewayUrl(nextUrl) {
  customGatewayUrl = nextUrl ? stripTrailingSlashes(nextUrl.trim()) : "";
  return customGatewayUrl;
}

export function getServiceUrls(hostOverride) {
  const host = (hostOverride || customApiHost || "localhost").trim();
  const gatewayApi = !hostOverride ? customGatewayUrl : "";
  const build = (envKey, port) => {
    const explicit = readEnv(envKey);
    if (explicit && !hostOverride) {
      return stripTrailingSlashes(explicit);
    }
    if (gatewayApi) {
      return gatewayApi;
    }
    return `http://${host}:${port}`;
  };

  return {
    gatewayUrl: gatewayApi ? gatewayApi.replace(/\/api$/i, "") : `http://${host}:${DEFAULT_PORTS.gateway}`,
    studentUrl: build("EXPO_PUBLIC_STUDENT_API_URL", DEFAULT_PORTS.student),
    classroomUrl: build("EXPO_PUBLIC_CLASSROOM_API_URL", DEFAULT_PORTS.classroom),
    activityUrl: build("EXPO_PUBLIC_ACTIVITY_API_URL", DEFAULT_PORTS.activity),
    gradeUrl: build("EXPO_PUBLIC_GRADE_API_URL", DEFAULT_PORTS.grade),
    identityUrl: build("EXPO_PUBLIC_IDENTITY_API_URL", DEFAULT_PORTS.identity),
    notificationUrl: build("EXPO_PUBLIC_NOTIFICATION_API_URL", DEFAULT_PORTS.notification),
  };
}
