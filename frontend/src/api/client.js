const env = import.meta.env ?? {};

function stripTrailingSlashes(url) {
  return url.replace(/\/+$/, "");
}

export function resolveServiceUrls(sourceEnv = env) {
  const gatewayApi = sourceEnv.VITE_API_GATEWAY_URL ? stripTrailingSlashes(sourceEnv.VITE_API_GATEWAY_URL) : "";
  const gatewayOrigin = gatewayApi ? gatewayApi.replace(/\/api$/i, "") : "http://localhost:8080";
  const pick = (key, fallbackDirect) =>
    stripTrailingSlashes(sourceEnv[key] || gatewayApi || fallbackDirect);

  return {
    gatewayUrl: gatewayOrigin,
    studentUrl: pick("VITE_STUDENT_API_URL", "http://localhost:8081"),
    classroomUrl: pick("VITE_CLASSROOM_API_URL", "http://localhost:8082"),
    activityUrl: pick("VITE_ACTIVITY_API_URL", "http://localhost:8083"),
    gradeUrl: pick("VITE_GRADE_API_URL", "http://localhost:8084"),
    identityUrl: pick("VITE_IDENTITY_API_URL", "http://localhost:8085"),
    notificationUrl: pick("VITE_NOTIFICATION_API_URL", "http://localhost:8086"),
  };
}

const urls = resolveServiceUrls(env);
export const gatewayUrl = urls.gatewayUrl;
export const studentUrl = urls.studentUrl;
export const classroomUrl = urls.classroomUrl;
export const activityUrl = urls.activityUrl;
export const gradeUrl = urls.gradeUrl;
export const identityUrl = urls.identityUrl;
export const notificationUrl = urls.notificationUrl;

const TOKEN_KEY = "edutrack_access_token";
const USER_KEY = "edutrack_auth_user";

let memoryToken = null;
let memoryUser = null;

function getStorage() {
  try {
    return typeof globalThis !== "undefined" && globalThis.localStorage ? globalThis.localStorage : null;
  } catch {
    return null;
  }
}

export function getAuthToken() {
  const storage = getStorage();
  if (storage) {
    return storage.getItem(TOKEN_KEY) || memoryToken;
  }
  return memoryToken;
}

export function getAuthUser() {
  const storage = getStorage();
  if (storage) {
    const raw = storage.getItem(USER_KEY);
    if (raw) {
      try {
        return JSON.parse(raw);
      } catch {
        return null;
      }
    }
  }
  return memoryUser;
}

export function setAuthSession({ accessToken, user }) {
  memoryToken = accessToken || null;
  memoryUser = user || null;
  const storage = getStorage();
  if (storage) {
    if (accessToken) {
      storage.setItem(TOKEN_KEY, accessToken);
    } else {
      storage.removeItem(TOKEN_KEY);
    }
    if (user) {
      storage.setItem(USER_KEY, JSON.stringify(user));
    } else {
      storage.removeItem(USER_KEY);
    }
  }
}

export function clearAuthSession() {
  memoryToken = null;
  memoryUser = null;
  const storage = getStorage();
  if (storage) {
    storage.removeItem(TOKEN_KEY);
    storage.removeItem(USER_KEY);
  }
}

export async function request(url, { method = "GET", data, signal, skipAuth = false } = {}) {
  const options = { method, signal };
  const headers = {};
  if (data !== undefined) {
    headers["Content-Type"] = "application/json";
    options.body = JSON.stringify(data);
  }
  if (!skipAuth) {
    const token = getAuthToken();
    if (token) {
      headers.Authorization = `Bearer ${token}`;
    }
  }
  if (Object.keys(headers).length > 0) {
    options.headers = headers;
  }

  let response;
  try {
    response = await fetch(url, options);
  } catch (error) {
    if (signal?.aborted) throw error;
    throw new Error("Could not reach the service. Check your connection and try again.", { cause: error });
  }

  if (!response.ok) {
    const problem = await response.json().catch(() => null);
    if (response.status === 401) {
      throw new Error(problem?.message || "Authentication required. Please sign in to continue.");
    }
    if (response.status === 403) {
      throw new Error(problem?.message || "You do not have permission to access this resource.");
    }
    if (response.status === 404) {
      throw new Error(problem?.message || "Record not found.");
    }
    if (response.status === 400) {
      const messages = Object.entries(problem?.fields ?? {})
        .map(([field, message]) => field + " " + message);
      throw new Error(messages.join(". ") || problem?.message || "Check the values and try again.");
    }
    if (response.status === 409) {
      throw new Error(problem?.message || "Conflict with an existing record or newer version.");
    }
    if (response.status === 503) {
      throw new Error(problem?.message || "Dependent service is temporarily unavailable.");
    }
    throw new Error(`Request failed (HTTP ${response.status}). Please try again.`);
  }

  // Both Spring controllers return void on DELETE (usually HTTP 200).
  if (method === "DELETE" || response.status === 204) return;
  return response.json();
}
