import {
  identityUrl,
  request,
  setAuthSession,
  clearAuthSession,
  getRefreshToken,
  isSharedDeviceMode,
} from "./client.js";

export async function login(email, password, { sharedDevice = false } = {}) {
  const session = await request(`${identityUrl}/auth/login`, {
    method: "POST",
    data: { email, password },
    skipAuth: true,
  });
  setAuthSession({ ...session, sharedDevice });
  return session;
}

export async function refreshSession() {
  const refreshToken = getRefreshToken();
  if (!refreshToken) {
    throw new Error("Nenhuma sessão renovável disponível.");
  }
  const sharedDevice = isSharedDeviceMode();
  const session = await request(`${identityUrl}/auth/refresh`, {
    method: "POST",
    data: { refreshToken },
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
  const refreshToken = getRefreshToken();
  clearAuthSession();
  if (refreshToken && typeof fetch === "function") {
    // Best-effort server-side family revocation without blocking UI sign-out
    Promise.resolve(
      fetch(`${identityUrl}/auth/logout`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ refreshToken }),
      })
    ).catch(() => {});
  }
}
