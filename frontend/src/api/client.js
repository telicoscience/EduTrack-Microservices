const env = import.meta.env ?? {};

export const studentUrl = (env.VITE_STUDENT_API_URL || "http://localhost:8081").replace(/\/+$/, "");
export const classroomUrl = (env.VITE_CLASSROOM_API_URL || "http://localhost:8082").replace(/\/+$/, "");
export const activityUrl = (env.VITE_ACTIVITY_API_URL || "http://localhost:8083").replace(/\/+$/, "");
export const gradeUrl = (env.VITE_GRADE_API_URL || "http://localhost:8084").replace(/\/+$/, "");

export async function request(url, { method = "GET", data, signal } = {}) {
  const options = { method, signal };
  if (data !== undefined) {
    options.headers = { "Content-Type": "application/json" };
    options.body = JSON.stringify(data);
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
