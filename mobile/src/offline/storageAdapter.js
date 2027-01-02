// Pluggable offline storage adapter for Boletim+ Mobile (ADR 0009 — Sprint 32 #109, #110).
// Strictly namespaces keys by userId and guarantees synchronous full purge on sign-out or account switch.

export const OFFLINE_PREFIX = "boletim_offline:";

export function createMemoryStorage() {
  const map = new Map();
  return {
    getItem(key) {
      return map.has(key) ? map.get(key) : null;
    },
    setItem(key, value) {
      map.set(key, String(value));
    },
    removeItem(key) {
      map.delete(key);
    },
    keys() {
      return [...map.keys()];
    },
  };
}

let fallbackMemoryStorage = null;

export function getDefaultOfflineStorage() {
  try {
    if (typeof globalThis !== "undefined" && globalThis.localStorage) {
      const ls = globalThis.localStorage;
      return {
        getItem: (key) => ls.getItem(key),
        setItem: (key, value) => ls.setItem(key, String(value)),
        removeItem: (key) => ls.removeItem(key),
        keys: () => {
          const out = [];
          for (let i = 0; i < ls.length; i += 1) {
            const k = ls.key(i);
            if (k !== null) out.push(k);
          }
          return out;
        },
      };
    }
  } catch {
    // Fall back to in-memory storage when Web Storage is unavailable
  }
  if (!fallbackMemoryStorage) {
    fallbackMemoryStorage = createMemoryStorage();
  }
  return fallbackMemoryStorage;
}

export function buildUserKey(userId, bucket) {
  if (userId === null || userId === undefined || String(userId).trim() === "") {
    throw new Error("Offline storage requires a non-empty userId for account isolation");
  }
  return `${OFFLINE_PREFIX}${String(userId).trim()}:${bucket}`;
}

export function readJson(storage, key, fallback = null) {
  if (!storage) return fallback;
  try {
    const raw = storage.getItem(key);
    if (!raw) return fallback;
    return JSON.parse(raw);
  } catch {
    return fallback;
  }
}

export function writeJson(storage, key, value) {
  if (!storage) return false;
  try {
    storage.setItem(key, JSON.stringify(value));
    return true;
  } catch {
    return false;
  }
}

export function purgeUserOfflineData(storage, userId) {
  if (!storage || userId === null || userId === undefined) return 0;
  const prefix = `${OFFLINE_PREFIX}${String(userId).trim()}:`;
  const keys = typeof storage.keys === "function" ? storage.keys() : [];
  let removed = 0;
  for (const key of keys) {
    if (key.startsWith(prefix)) {
      storage.removeItem(key);
      removed += 1;
    }
  }
  return removed;
}

export function purgeAllOfflineData(storage = getDefaultOfflineStorage()) {
  if (!storage) return 0;
  const keys = typeof storage.keys === "function" ? storage.keys() : [];
  let removed = 0;
  for (const key of keys) {
    if (key.startsWith(OFFLINE_PREFIX)) {
      storage.removeItem(key);
      removed += 1;
    }
  }
  return removed;
}

/**
 * Purges offline data belonging to any user other than `keepUserId`.
 * Preserves pending drafts when the SAME teacher re-authenticates after 401 session expiry,
 * while guaranteeing zero cross-account leakage if a different user signs in on the device.
 */
export function purgeOtherUsersOfflineData(storage = getDefaultOfflineStorage(), keepUserId) {
  if (!storage) return 0;
  const allowedPrefix = keepUserId != null ? `${OFFLINE_PREFIX}${String(keepUserId).trim()}:` : null;
  const keys = typeof storage.keys === "function" ? storage.keys() : [];
  let removed = 0;
  for (const key of keys) {
    if (key.startsWith(OFFLINE_PREFIX) && (!allowedPrefix || !key.startsWith(allowedPrefix))) {
      storage.removeItem(key);
      removed += 1;
    }
  }
  return removed;
}
