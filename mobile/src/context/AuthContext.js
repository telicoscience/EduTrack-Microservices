import React, { createContext, useContext, useState } from "react";
import { login as apiLogin, logout as apiLogout } from "../api/boletimApi";
import {
  getDefaultOfflineStorage,
  purgeAllOfflineData,
  purgeOtherUsersOfflineData,
} from "../offline/storageAdapter";

const AuthContext = createContext(null);

export function AuthProvider({ children }) {
  const [session, setSession] = useState(null);

  async function signIn(email, password) {
    const result = await apiLogin(email, password);
    const activeUserId = result?.user?.id ?? result?.user?.email;
    // Account-switch isolation: wipe offline caches/queues belonging to any other user,
    // while keeping pending drafts intact when the same teacher re-authenticates after 401 expiry.
    purgeOtherUsersOfflineData(getDefaultOfflineStorage(), activeUserId);
    setSession(result);
    return result;
  }

  function signOut() {
    apiLogout();
    // Guaranteed synchronous local wipe on logout (ADR 0009 — #113)
    purgeAllOfflineData(getDefaultOfflineStorage());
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
