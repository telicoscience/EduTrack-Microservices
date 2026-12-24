import React, { createContext, useContext, useState } from "react";
import { login as apiLogin, logout as apiLogout } from "../api/boletimApi";

const AuthContext = createContext(null);

export function AuthProvider({ children }) {
  const [session, setSession] = useState(null);

  async function signIn(email, password) {
    const result = await apiLogin(email, password);
    setSession(result);
    return result;
  }

  function signOut() {
    apiLogout();
    setSession(null);
  }

  return (
    <AuthContext.Provider
      value={{
        session,
        user: session?.user ?? null,
        token: session?.accessToken ?? null,
        isAuthenticated: Boolean(session?.accessToken),
        signIn,
        signOut,
      }}
    >
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth() {
  return useContext(AuthContext);
}
