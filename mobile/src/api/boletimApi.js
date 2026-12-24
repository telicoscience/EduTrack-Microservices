import { getServiceUrls } from "./config.js";

let authToken = null;
let authUser = null;

export class ApiError extends Error {
  constructor(message, { status = 0, code = "UNKNOWN", fields = null } = {}) {
    super(message);
    this.name = "ApiError";
    this.status = status;
    this.code = code;
    this.fields = fields;
  }
}

export function getAuthToken() {
  return authToken;
}

export function getAuthUser() {
  return authUser;
}

export function setAuthSession({ accessToken, user } = {}) {
  authToken = accessToken || null;
  authUser = user || null;
}

export function clearAuthSession() {
  authToken = null;
  authUser = null;
}

export async function request(url, { method = "GET", data, signal, skipAuth = false } = {}) {
  const headers = { Accept: "application/json" };
  const options = { method, headers, signal };

  if (data !== undefined) {
    headers["Content-Type"] = "application/json";
    options.body = JSON.stringify(data);
  }

  if (!skipAuth && authToken) {
    headers.Authorization = `Bearer ${authToken}`;
  }

  let response;
  try {
    response = await fetch(url, options);
  } catch (error) {
    if (signal?.aborted) throw error;
    throw new ApiError(
      "Não foi possível conectar ao servidor. Verifique se os microsserviços estão ativos e o endereço da API está correto.",
      { status: 0, code: "NETWORK_ERROR" }
    );
  }

  if (!response.ok) {
    const problem = await response.json().catch(() => null);
    if (response.status === 401) {
      throw new ApiError(
        problem?.message || "Sessão expirada ou credenciais inválidas. Faça login novamente.",
        { status: 401, code: "UNAUTHORIZED" }
      );
    }
    if (response.status === 403) {
      throw new ApiError(
        problem?.message || "Você não tem permissão para acessar este recurso. Caso o vínculo tenha sido revogado, contate a escola.",
        { status: 403, code: "FORBIDDEN" }
      );
    }
    if (response.status === 404) {
      throw new ApiError(problem?.message || "Registro não encontrado.", { status: 404, code: "NOT_FOUND" });
    }
    if (response.status === 400) {
      const fieldErrors = problem?.fields ?? null;
      const details = fieldErrors
        ? Object.entries(fieldErrors).map(([field, msg]) => `${field}: ${msg}`).join(". ")
        : "";
      throw new ApiError(
        details || problem?.message || "Verifique os dados informados e tente novamente.",
        { status: 400, code: "BAD_REQUEST", fields: fieldErrors }
      );
    }
    if (response.status === 409) {
      throw new ApiError(
        problem?.message || "Conflito de versão ou registro duplicado. Atualize a tela e tente novamente.",
        { status: 409, code: "CONFLICT" }
      );
    }
    if (response.status === 503) {
      throw new ApiError(
        problem?.message || "Um serviço dependente está temporariamente indisponível. Tente novamente em instantes.",
        { status: 503, code: "SERVICE_UNAVAILABLE" }
      );
    }
    throw new ApiError(`Falha na requisição (HTTP ${response.status}). Tente novamente.`, {
      status: response.status,
      code: "HTTP_ERROR",
    });
  }

  if (method === "DELETE" || response.status === 204) {
    return null;
  }
  return response.json();
}

export async function login(email, password) {
  const { identityUrl } = getServiceUrls();
  const session = await request(`${identityUrl}/auth/login`, {
    method: "POST",
    data: { email: email.trim(), password },
    skipAuth: true,
  });
  setAuthSession(session);
  return session;
}

export function logout() {
  clearAuthSession();
}

export function getIdentityHealth(signal) {
  const { identityUrl } = getServiceUrls();
  return request(`${identityUrl}/auth/health`, { signal, skipAuth: true });
}

export function getMyStudentProfile(signal) {
  const { studentUrl } = getServiceUrls();
  return request(`${studentUrl}/students/me`, { signal });
}

export function getMyActiveDependents(signal) {
  const { studentUrl } = getServiceUrls();
  return request(`${studentUrl}/guardians/me/students`, { signal });
}

export function getAccessibleStudents(signal) {
  const { studentUrl } = getServiceUrls();
  return request(`${studentUrl}/students`, { signal });
}

export function getSubjects(signal) {
  const { classroomUrl } = getServiceUrls();
  return request(`${classroomUrl}/subjects`, { signal });
}

export function getAcademicPeriods(signal) {
  const { classroomUrl } = getServiceUrls();
  return request(`${classroomUrl}/academic-periods`, { signal });
}

export function getMyTeachingAssignments(signal) {
  const { classroomUrl } = getServiceUrls();
  return request(`${classroomUrl}/teachers/me/assignments`, { signal });
}

export function getClassroomEnrollments(classroomId, { academicPeriodId, status = "ACTIVE" } = {}, signal) {
  const { classroomUrl } = getServiceUrls();
  const params = new URLSearchParams();
  if (academicPeriodId != null) params.set("academicPeriodId", String(academicPeriodId));
  if (status) params.set("status", status);
  const qs = params.toString();
  return request(`${classroomUrl}/classrooms/${classroomId}/enrollments${qs ? `?${qs}` : ""}`, { signal });
}

export function getActivitiesForContext({ classroomId, subjectId, academicPeriodId } = {}, signal) {
  const { activityUrl } = getServiceUrls();
  const params = new URLSearchParams();
  if (classroomId != null) params.set("classroomId", String(classroomId));
  if (subjectId != null) params.set("subjectId", String(subjectId));
  if (academicPeriodId != null) params.set("academicPeriodId", String(academicPeriodId));
  const qs = params.toString();
  return request(`${activityUrl}/activities${qs ? `?${qs}` : ""}`, { signal });
}

export function getGrades({ studentId, activityId, classroomId, subjectId, academicPeriodId, status } = {}, signal) {
  const { gradeUrl } = getServiceUrls();
  const params = new URLSearchParams();
  if (studentId != null) params.set("studentId", String(studentId));
  if (activityId != null) params.set("activityId", String(activityId));
  if (classroomId != null) params.set("classroomId", String(classroomId));
  if (subjectId != null) params.set("subjectId", String(subjectId));
  if (academicPeriodId != null) params.set("academicPeriodId", String(academicPeriodId));
  if (status) params.set("status", status);
  const qs = params.toString();
  return request(`${gradeUrl}/grades${qs ? `?${qs}` : ""}`, { signal });
}

export function recordGrade(payload) {
  const { gradeUrl } = getServiceUrls();
  return request(`${gradeUrl}/grades`, { method: "POST", data: payload });
}

export function updateGrade(gradeId, payload) {
  const { gradeUrl } = getServiceUrls();
  return request(`${gradeUrl}/grades/${gradeId}`, { method: "PUT", data: payload });
}

export function getStudentReportCard(studentId, { academicPeriodId, publishedOnly = true } = {}, signal) {
  const { gradeUrl } = getServiceUrls();
  const params = new URLSearchParams();
  if (academicPeriodId != null) params.set("academicPeriodId", String(academicPeriodId));
  params.set("publishedOnly", String(Boolean(publishedOnly)));
  return request(`${gradeUrl}/report-cards/student/${studentId}?${params.toString()}`, { signal });
}
