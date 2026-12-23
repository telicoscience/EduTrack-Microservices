import { useState } from "react";
import { login as apiLogin, logout as apiLogout } from "../api/AuthApi";
import { getAuthToken, getAuthUser } from "../api/client";
import { AuthContext } from "./useAuth";

export function AuthProvider({ children }) {
  const [token, setToken] = useState(() => getAuthToken());
  const [user, setUser] = useState(() => getAuthUser());

  async function signIn(email, password) {
    const session = await apiLogin(email, password);
    setToken(session.accessToken);
    setUser(session.user);
    return session;
  }

  function signOut() {
    apiLogout();
    setToken(null);
    setUser(null);
  }

  return (
    <AuthContext.Provider value={{ token, user, isAuthenticated: Boolean(token), signIn, signOut }}>
      {children}
    </AuthContext.Provider>
  );
}
