export const DRAFT_KEY_PREFIX = "edutrack_grade_draft:";

export function buildDraftKey(userId, assignmentId, activityId) {
  if (!userId || !assignmentId || !activityId) return null;
  return `${DRAFT_KEY_PREFIX}${userId}:${assignmentId}:${activityId}`;
}

export function loadScopedDrafts(storage, userId, assignmentId, activityId) {
  const key = buildDraftKey(userId, assignmentId, activityId);
  if (!key || !storage) return {};
  try {
    const raw = storage.getItem(key);
    if (!raw) return {};
    const parsed = JSON.parse(raw);
    if (!parsed || typeof parsed !== "object" || !parsed.entries || typeof parsed.entries !== "object") {
      return {};
    }
    return parsed.entries;
  } catch {
    return {};
  }
}

export function saveScopedDrafts(storage, userId, assignmentId, activityId, entries) {
  const key = buildDraftKey(userId, assignmentId, activityId);
  if (!key || !storage) return;
  const keys = Object.keys(entries || {});
  if (keys.length === 0) {
    storage.removeItem(key);
    return;
  }
  storage.setItem(
    key,
    JSON.stringify({
      updatedAt: new Date().toISOString(),
      entries,
    })
  );
}

export function clearScopedDrafts(storage, userId, assignmentId, activityId) {
  const key = buildDraftKey(userId, assignmentId, activityId);
  if (!key || !storage) return;
  storage.removeItem(key);
}

export function clearAssignmentDrafts(storage, userId, assignmentId) {
  if (!storage || !userId || !assignmentId) return;
  const prefix = `${DRAFT_KEY_PREFIX}${userId}:${assignmentId}:`;
  const keysToRemove = [];
  for (let i = 0; i < storage.length; i++) {
    const key = storage.key(i);
    if (key && key.startsWith(prefix)) {
      keysToRemove.push(key);
    }
  }
  keysToRemove.forEach((key) => storage.removeItem(key));
}

export function clearAllGradeDrafts(storage) {
  if (!storage) return;
  const keysToRemove = [];
  for (let i = 0; i < storage.length; i++) {
    const key = storage.key(i);
    if (key && key.startsWith(DRAFT_KEY_PREFIX)) {
      keysToRemove.push(key);
    }
  }
  keysToRemove.forEach((key) => storage.removeItem(key));
}

export function parseGridScore(rawInput, maxScore = 10) {
  const trimmed = String(rawInput ?? "").trim().replace(",", ".");
  if (trimmed === "") {
    return { valid: true, value: null, error: "" };
  }
  const num = Number(trimmed);
  if (Number.isNaN(num) || !Number.isFinite(num)) {
    return { valid: false, value: null, error: "Informe um número decimal válido (ex.: 7,5) ou deixe em branco para pendente." };
  }
  if (num < 0) {
    return { valid: false, value: null, error: "A nota não pode ser negativa." };
  }
  if (maxScore != null && num > Number(maxScore)) {
    return {
      valid: false,
      value: null,
      error: `A nota não pode ultrapassar o máximo permitido (${Number(maxScore).toFixed(2).replace(".", ",")}).`,
    };
  }
  return { valid: true, value: Math.round(num * 100) / 100, error: "" };
}

export function parseBatchPaste(rawText, rows, { overwriteExisting = false, maxScore = 10 } = {}) {
  const lines = String(rawText ?? "")
    .split(/\r?\n/)
    .map((line) => line.trim())
    .filter(Boolean);

  const byRegistration = new Map();
  for (const row of rows || []) {
    if (row.registration && row.registration !== "—") {
      byRegistration.set(String(row.registration).trim().toUpperCase(), row);
    }
  }

  const seenRegistrations = new Set();
  const matched = [];
  const skippedExisting = [];
  const duplicates = [];
  const unmatched = [];
  const invalid = [];

  for (const line of lines) {
    const parts = line.split(/[\t;]+/).map((p) => p.trim());
    let reg = parts[0] || "";
    let scoreRaw = parts.length >= 2 ? parts[parts.length - 1] : "";
    if (parts.length === 1) {
      const spaceParts = line.split(/\s+/);
      if (spaceParts.length >= 2) {
        reg = spaceParts[0];
        scoreRaw = spaceParts[spaceParts.length - 1];
      }
    }
    const normReg = reg.trim().toUpperCase();
    const targetRow = byRegistration.get(normReg);
    if (!targetRow) {
      unmatched.push({ line, registration: reg });
      continue;
    }
    if (seenRegistrations.has(normReg)) {
      duplicates.push({ line, registration: reg, studentName: targetRow.studentName });
      continue;
    }
    seenRegistrations.add(normReg);

    const parsed = parseGridScore(scoreRaw, maxScore);
    if (!parsed.valid) {
      invalid.push({ line, registration: reg, studentName: targetRow.studentName, error: parsed.error });
      continue;
    }
    const alreadyFilled = String(targetRow.inputValue ?? "").trim() !== "";
    if (alreadyFilled && !overwriteExisting) {
      skippedExisting.push({
        sid: targetRow.sid,
        registration: reg,
        studentName: targetRow.studentName,
        currentValue: targetRow.inputValue,
        incomingValue: scoreRaw,
      });
      continue;
    }
    matched.push({
      sid: targetRow.sid,
      registration: reg,
      studentName: targetRow.studentName,
      scoreRaw: scoreRaw.replace(".", ","),
      numericValue: parsed.value,
    });
  }

  return { matched, skippedExisting, duplicates, unmatched, invalid };
}

export function computeClassGridSummary(rows, passingScore = 6) {
  let gradedCount = 0;
  let missingCount = 0;
  let zeroCount = 0;
  let draftCount = 0;
  let publishedCount = 0;
  let pendingSyncCount = 0;
  let conflictCount = 0;
  let failedCount = 0;
  let sum = 0;
  let passingCount = 0;

  for (const row of rows) {
    if (row.syncState === "PENDING_DRAFT") pendingSyncCount++;
    if (row.syncState === "CONFLICT") conflictCount++;
    if (row.syncState === "FAILED") failedCount++;

    const effectiveStatus = row.serverGrade?.status || "DRAFT";
    if (effectiveStatus === "PUBLISHED") publishedCount++;
    else if (row.serverGrade) draftCount++;

    const parsed = parseGridScore(row.inputValue, null);
    if (parsed.valid && parsed.value !== null) {
      gradedCount++;
      sum += parsed.value;
      if (parsed.value === 0) zeroCount++;
      if (parsed.value >= passingScore) passingCount++;
    } else if (parsed.valid && parsed.value === null) {
      missingCount++;
    }
  }

  return {
    totalStudents: rows.length,
    gradedCount,
    missingCount,
    zeroCount,
    draftCount,
    publishedCount,
    pendingSyncCount,
    conflictCount,
    failedCount,
    provisionalMean: gradedCount > 0 ? Math.round((sum / gradedCount) * 100) / 100 : null,
    provisionalPassingCount: passingCount,
  };
}
