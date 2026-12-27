import { useState } from "react";
import { login as apiLogin, logout as apiLogout } from "../api/AuthApi";
import { getAuthToken, getAuthUser, isSharedDeviceMode } from "../api/client";
import { AuthContext } from "./useAuth";

export function AuthProvider({ children }) {
  const [token, setToken] = useState(() => getAuthToken());
  const [user, setUser] = useState(() => getAuthUser());
  const [sharedDevice, setSharedDevice] = useState(() => isSharedDeviceMode());

  async function signIn(email, password, options = {}) {
    const session = await apiLogin(email, password, options);
    setToken(session.accessToken);
    setUser(session.user);
    setSharedDevice(Boolean(options.sharedDevice));
    return session;
  }

  function signOut() {
    apiLogout();
    setToken(null);
    setUser(null);
    setSharedDevice(false);
  }

  return (
    <AuthContext.Provider value={{ token, user, sharedDevice, isAuthenticated: Boolean(token), signIn, signOut }}>
      {children}
    </AuthContext.Provider>
  );
}
