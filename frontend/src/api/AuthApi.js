import { identityUrl, request, setAuthSession, clearAuthSession } from "./client.js";

export async function login(email, password, { sharedDevice = false } = {}) {
  const session = await request(`${identityUrl}/auth/login`, {
    method: "POST",
    data: { email, password },
    skipAuth: true,
  });
  setAuthSession({ ...session, sharedDevice });
  return session;
}

export function getCurrentUser(signal) {
  return request(`${identityUrl}/auth/me`, { signal });
}

export function checkIdentityHealth(signal) {
  return request(`${identityUrl}/auth/health`, { signal, skipAuth: true });
}

export function logout() {
  clearAuthSession();
}
