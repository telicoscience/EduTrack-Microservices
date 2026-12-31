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
const REFRESH_TOKEN_KEY = "edutrack_refresh_token";
const USER_KEY = "edutrack_auth_user";

let memoryToken = null;
let memoryRefreshToken = null;
let memoryUser = null;
let sharedDeviceMode = false;

function getStorage() {
  try {
    return typeof globalThis !== "undefined" && globalThis.localStorage ? globalThis.localStorage : null;
  } catch {
    return null;
  }
}

export function isSharedDeviceMode() {
  return sharedDeviceMode;
}

export function setSharedDeviceMode(enabled) {
  sharedDeviceMode = Boolean(enabled);
}

export function getAuthToken() {
  if (sharedDeviceMode) return memoryToken;
  const storage = getStorage();
  if (storage) {
    return storage.getItem(TOKEN_KEY) || memoryToken;
  }
  return memoryToken;
}

export function getRefreshToken() {
  if (sharedDeviceMode) return memoryRefreshToken;
  const storage = getStorage();
  if (storage) {
    return storage.getItem(REFRESH_TOKEN_KEY) || memoryRefreshToken;
  }
  return memoryRefreshToken;
}

export function getAuthUser() {
  if (sharedDeviceMode) return memoryUser;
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

export function setAuthSession({ accessToken, refreshToken, user, sharedDevice = false }) {
  sharedDeviceMode = Boolean(sharedDevice);
  memoryToken = accessToken || null;
  memoryRefreshToken = refreshToken || null;
  memoryUser = user || null;
  const storage = getStorage();
  if (storage) {
    if (sharedDeviceMode) {
      storage.removeItem(TOKEN_KEY);
      storage.removeItem(REFRESH_TOKEN_KEY);
      storage.removeItem(USER_KEY);
      clearStoredGradeDrafts(storage);
      return;
    }
    if (accessToken) {
      storage.setItem(TOKEN_KEY, accessToken);
    } else {
      storage.removeItem(TOKEN_KEY);
    }
    if (refreshToken) {
      storage.setItem(REFRESH_TOKEN_KEY, refreshToken);
    } else {
      storage.removeItem(REFRESH_TOKEN_KEY);
    }
    if (user) {
      storage.setItem(USER_KEY, JSON.stringify(user));
    } else {
      storage.removeItem(USER_KEY);
    }
  }
}

function clearStoredGradeDrafts(storage) {
  const keysToRemove = [];
  for (let i = 0; i < storage.length; i++) {
    const key = storage.key(i);
    if (key && key.startsWith("edutrack_grade_draft:")) {
      keysToRemove.push(key);
    }
  }
  keysToRemove.forEach((key) => storage.removeItem(key));
}

export function clearAuthSession() {
  memoryToken = null;
  memoryRefreshToken = null;
  memoryUser = null;
  sharedDeviceMode = false;
  const storage = getStorage();
  if (storage) {
    storage.removeItem(TOKEN_KEY);
    storage.removeItem(REFRESH_TOKEN_KEY);
    storage.removeItem(USER_KEY);
    // Clear scoped grade drafts on sign-out so no unsaved edits leak across accounts
    clearStoredGradeDrafts(storage);
  }
}

export async function request(url, { method = "GET", data, signal, skipAuth = false, headers: extraHeaders } = {}) {
  const options = { method, signal };
  const headers = { ...(extraHeaders || {}) };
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
    throw new Error("Não foi possível alcançar o serviço. Verifique sua conexão e tente novamente.", { cause: error });
  }

  if (!response.ok) {
    const problem = await response.json().catch(() => null);
    const makeError = (message) => {
      const err = new Error(message);
      err.status = response.status;
      return err;
    };
    if (response.status === 401) {
      throw makeError(problem?.message || "Autenticação obrigatória. Faça login para continuar.");
    }
    if (response.status === 403) {
      throw makeError(problem?.message || "Você não tem permissão para acessar este recurso.");
    }
    if (response.status === 404) {
      throw makeError(problem?.message || "Registro não encontrado.");
    }
    if (response.status === 400 || response.status === 422) {
      const messages = Object.entries(problem?.fields ?? {})
        .map(([field, message]) => field + " " + message);
      throw makeError(messages.join(". ") || problem?.message || "Verifique os valores informados e tente novamente.");
    }
    if (response.status === 409) {
      throw makeError(problem?.message || "Conflito com registro existente ou versão mais recente.");
    }
    if (response.status === 503) {
      throw makeError(problem?.message || "Serviço dependente temporariamente indisponível.");
    }
    throw makeError(`Falha na requisição (HTTP ${response.status}). Tente novamente.`);
  }

  // Both Spring controllers return void on DELETE (usually HTTP 200).
  if (method === "DELETE" || response.status === 204) return;
  return response.json();
}
