import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import { getGradeById, recordGrade, recordGradesBatch, updateGrade } from "../api/GradesApi.js";
import { isSharedDeviceMode } from "../api/client.js";
import {
  clearScopedDrafts,
  computeClassGridSummary,
  loadScopedDrafts,
  parseBatchPaste,
  parseGridScore,
  saveScopedDrafts,
} from "../domain/gradeDraftStore.js";

function formatScore(value) {
  return value === null || value === undefined ? "—" : Number(value).toFixed(2).replace(".", ",");
}

function formatTime(date) {
  if (!date) return "";
  const h = String(date.getHours()).padStart(2, "0");
  const m = String(date.getMinutes()).padStart(2, "0");
  return `${h}h${m}`;
}

function getLocalStorageSafe(sharedDevice) {
  if (sharedDevice || isSharedDeviceMode()) return null;
  try {
    return typeof window !== "undefined" ? window.localStorage : null;
  } catch {
    return null;
  }
}

function buildIdempotencyKey(userId, assignmentId, activityId, studentId, score, excused) {
  return `g:${userId}:${assignmentId}:${activityId}:${studentId}:${excused ? "EXC" : (score ?? "NULL")}`;
}

function SyncBadge({ state, serverStatus, excused }) {
  if (state === "SAVING") return <span className="badge">Salvando…</span>;
  if (state === "PENDING_DRAFT") return <span className="badge badge-warn">Alteração em memória</span>;
  if (state === "FAILED") return <span className="badge badge-danger">Falha — Reenviar</span>;
  if (state === "CONFLICT") return <span className="badge badge-danger">Conflito de versão</span>;
  if (excused) return <span className="badge">Dispensado (justificado)</span>;
  if (serverStatus === "PUBLISHED") return <span className="badge badge-good">Publicada</span>;
  if (serverStatus === "DRAFT") return <span className="badge">Salva (rascunho)</span>;
  return <span className="badge badge-muted">Sem lançamento</span>;
}

function ClassGradeGridBody({
  userId,
  assignmentId,
  activeContext,
  activeActivities,
  effectiveActivityId,
  activeActivity,
  onSelectActivity,
  roster,
  grades,
  studentsLookup,
  passingScore,
  sharedDevice,
  onDirtyChange,
  onGradeSynced,
}) {
  const initialDrafts = useMemo(
    () => loadScopedDrafts(getLocalStorageSafe(sharedDevice), userId, assignmentId, effectiveActivityId),
    [userId, assignmentId, effectiveActivityId, sharedDevice]
  );

  const [draftEntries, setDraftEntries] = useState(() => initialDrafts);
  const [excusedOverrides, setExcusedOverrides] = useState({});
  const [rowStates, setRowStates] = useState(() => {
    const next = {};
    Object.keys(initialDrafts).forEach((studentId) => {
      next[studentId] = { syncState: "PENDING_DRAFT", error: "", conflictServerGrade: null };
    });
    return next;
  });
  const [recoveredCount, setRecoveredCount] = useState(() => Object.keys(initialDrafts).length);
  const [errorSummary, setErrorSummary] = useState([]);
  const [batchMessage, setBatchMessage] = useState("");
  const [batchError, setBatchError] = useState("");
  const [lastSavedAt, setLastSavedAt] = useState(null);
  const [savingBatch, setSavingBatch] = useState(false);
  const [publishDialogOpen, setPublishDialogOpen] = useState(false);
  const [publishing, setPublishing] = useState(false);

  // Colagem em lote por matrícula (P2)
  const [pasteText, setPasteText] = useState("");
  const [pasteOverwrite, setPasteOverwrite] = useState(false);
  const [pastePreview, setPastePreview] = useState(null);

  const inputRefs = useRef({});
  const errorSummaryRef = useRef(null);
  const confirmPublishRef = useRef(null);

  const serverGradeByStudent = useMemo(() => {
    const map = {};
    (grades || []).forEach((g) => {
      if (String(g.activityId) === effectiveActivityId) {
        map[String(g.studentId)] = g;
      }
    });
    return map;
  }, [grades, effectiveActivityId]);

  const rows = useMemo(() => {
    return (roster || []).map((enr) => {
      const sid = String(enr.studentId);
      const student = studentsLookup[enr.studentId];
      const serverGrade = serverGradeByStudent[sid] || null;
      const hasDraft = Object.prototype.hasOwnProperty.call(draftEntries, sid)
        || Object.prototype.hasOwnProperty.call(excusedOverrides, sid);
      const excused = Object.prototype.hasOwnProperty.call(excusedOverrides, sid)
        ? Boolean(excusedOverrides[sid])
        : Boolean(serverGrade?.excused);
      const inputValue = Object.prototype.hasOwnProperty.call(draftEntries, sid)
        ? draftEntries[sid]
        : serverGrade && serverGrade.score !== null && serverGrade.score !== undefined
          ? String(serverGrade.score).replace(".", ",")
          : "";
      const rowMeta = rowStates[sid] || {
        syncState: hasDraft ? "PENDING_DRAFT" : "SYNCED",
        error: "",
        conflictServerGrade: null,
      };
      return {
        studentId: enr.studentId,
        sid,
        studentName: student ? student.name : `Estudante #${enr.studentId}`,
        registration: student?.registration || "—",
        serverGrade,
        excused,
        inputValue,
        hasDraft,
        syncState: rowMeta.syncState,
        error: rowMeta.error,
        conflictServerGrade: rowMeta.conflictServerGrade,
      };
    });
  }, [roster, studentsLookup, serverGradeByStudent, draftEntries, excusedOverrides, rowStates]);

  const summary = useMemo(() => computeClassGridSummary(rows, passingScore), [rows, passingScore]);

  const hasUnsavedWork = summary.pendingSyncCount > 0 || summary.failedCount > 0 || summary.conflictCount > 0;
  useEffect(() => {
    onDirtyChange?.(hasUnsavedWork);
  }, [hasUnsavedWork, onDirtyChange]);

  useEffect(() => {
    if (!publishDialogOpen) return;
    confirmPublishRef.current?.focus();
    const onKeyDown = (e) => {
      if (e.key === "Escape") {
        e.preventDefault();
        setPublishDialogOpen(false);
      }
    };
    window.addEventListener("keydown", onKeyDown);
    return () => window.removeEventListener("keydown", onKeyDown);
  }, [publishDialogOpen]);

  function updateDraft(sid, nextValue) {
    const nextDrafts = { ...draftEntries, [sid]: nextValue };
    setDraftEntries(nextDrafts);
    if (nextValue.trim() !== "") {
      setExcusedOverrides((prev) => ({ ...prev, [sid]: false }));
    }
    saveScopedDrafts(getLocalStorageSafe(sharedDevice), userId, assignmentId, effectiveActivityId, nextDrafts);
    setRowStates((prev) => ({
      ...prev,
      [sid]: {
        syncState: "PENDING_DRAFT",
        error: "",
        conflictServerGrade: prev[sid]?.conflictServerGrade || null,
      },
    }));
    setErrorSummary((prev) => prev.filter((item) => item.sid !== sid));
    setBatchMessage("");
    setBatchError("");
  }

  function toggleExcused(sid, nextExcused) {
    setExcusedOverrides((prev) => ({ ...prev, [sid]: nextExcused }));
    if (nextExcused) {
      const nextDrafts = { ...draftEntries, [sid]: "" };
      setDraftEntries(nextDrafts);
      saveScopedDrafts(getLocalStorageSafe(sharedDevice), userId, assignmentId, effectiveActivityId, nextDrafts);
    }
    setRowStates((prev) => ({
      ...prev,
      [sid]: {
        syncState: "PENDING_DRAFT",
        error: "",
        conflictServerGrade: prev[sid]?.conflictServerGrade || null,
      },
    }));
    setErrorSummary((prev) => prev.filter((item) => item.sid !== sid));
    setBatchMessage("");
    setBatchError("");
  }

  function removeDraft(sid) {
    setDraftEntries((prev) => {
      const next = { ...prev };
      delete next[sid];
      saveScopedDrafts(getLocalStorageSafe(sharedDevice), userId, assignmentId, effectiveActivityId, next);
      return next;
    });
    setExcusedOverrides((prev) => {
      const next = { ...prev };
      delete next[sid];
      return next;
    });
  }

  function handleDiscardAllLocalDrafts() {
    clearScopedDrafts(getLocalStorageSafe(sharedDevice), userId, assignmentId, effectiveActivityId);
    setDraftEntries({});
    setExcusedOverrides({});
    setRowStates({});
    setErrorSummary([]);
    setRecoveredCount(0);
    setBatchMessage("Rascunhos locais descartados. Exibindo valores confirmados no servidor.");
    setBatchError("");
  }

  async function saveSingleRow(row, { forceVersion = null, targetStatus = null } = {}) {
    if (!activeActivity) return false;
    const parsed = row.excused
      ? { valid: true, value: null, error: "" }
      : parseGridScore(row.inputValue, activeActivity.maxScore);
    if (!parsed.valid) {
      setRowStates((prev) => ({
        ...prev,
        [row.sid]: { syncState: "FAILED", error: parsed.error, conflictServerGrade: null },
      }));
      setErrorSummary([{ sid: row.sid, studentName: row.studentName, message: parsed.error }]);
      setTimeout(() => errorSummaryRef.current?.focus(), 0);
      return false;
    }

    setRowStates((prev) => ({
      ...prev,
      [row.sid]: { syncState: "SAVING", error: "", conflictServerGrade: prev[row.sid]?.conflictServerGrade || null },
    }));

    try {
      const existing = row.serverGrade;
      const effectiveStatus = targetStatus || existing?.status || "DRAFT";
      let savedGrade = null;

      if (existing) {
        savedGrade = await updateGrade(existing.id, {
          score: parsed.value,
          excused: row.excused,
          status: effectiveStatus,
          reason: targetStatus === "PUBLISHED"
            ? "Publicada pela grade do Diário do Professor"
            : "Atualizada pela grade do Diário do Professor",
          expectedVersion: forceVersion ?? existing.version,
        });
      } else {
        savedGrade = await recordGrade(
          {
            studentId: row.studentId,
            activityId: activeActivity.id,
            score: parsed.value,
            excused: row.excused,
            status: effectiveStatus,
            reason: "Registrada pela grade do Diário do Professor",
          },
          {
            idempotencyKey: buildIdempotencyKey(
              userId, assignmentId, activeActivity.id, row.studentId, parsed.value, row.excused
            ),
          }
        );
      }

      removeDraft(row.sid);
      setRowStates((prev) => ({
        ...prev,
        [row.sid]: { syncState: "SYNCED", error: "", conflictServerGrade: null },
      }));
      setLastSavedAt(new Date());
      if (savedGrade) {
        onGradeSynced?.(savedGrade);
      }
      return true;
    } catch (err) {
      if (err.status === 409 && row.serverGrade?.id) {
        let latestServer = null;
        try {
          latestServer = await getGradeById(row.serverGrade.id);
        } catch {
          latestServer = null;
        }
        setRowStates((prev) => ({
          ...prev,
          [row.sid]: {
            syncState: "CONFLICT",
            error: "Esta nota foi alterada em outro dispositivo (por exemplo, Boletim+ Mobile). Concilie abaixo.",
            conflictServerGrade: latestServer,
          },
        }));
      } else {
        setRowStates((prev) => ({
          ...prev,
          [row.sid]: {
            syncState: "FAILED",
            error: err.message || "Não foi possível salvar a nota. Seu rascunho foi preservado.",
            conflictServerGrade: null,
          },
        }));
      }
      return false;
    }
  }

  async function handleSaveAllPending() {
    const targets = rows.filter((r) => r.syncState === "PENDING_DRAFT" || r.syncState === "FAILED");
    if (targets.length === 0 || !activeActivity) return;

    // 1. Validação local completa antes do envio + resumo de erros focável (padrão GOV.UK)
    const validationErrors = [];
    const validItems = [];
    for (const row of targets) {
      const parsed = row.excused
        ? { valid: true, value: null, error: "" }
        : parseGridScore(row.inputValue, activeActivity.maxScore);
      if (!parsed.valid) {
        validationErrors.push({ sid: row.sid, studentName: row.studentName, message: parsed.error });
        setRowStates((prev) => ({
          ...prev,
          [row.sid]: { syncState: "FAILED", error: parsed.error, conflictServerGrade: null },
        }));
      } else {
        validItems.push({ row, score: parsed.value });
      }
    }

    if (validationErrors.length > 0) {
      setErrorSummary(validationErrors);
      setBatchMessage("");
      setBatchError(`Revise ${validationErrors.length} campo(s) destacado(s) antes de enviar.`);
      setTimeout(() => errorSummaryRef.current?.focus(), 0);
      return;
    }

    setErrorSummary([]);
    setSavingBatch(true);
    setBatchMessage("");
    setBatchError("");

    const payloadItems = validItems.map(({ row, score }) => ({
      gradeId: row.serverGrade?.id ?? null,
      studentId: row.studentId,
      activityId: activeActivity.id,
      score,
      excused: row.excused,
      status: row.serverGrade?.status || "DRAFT",
      reason: "Salvo em lote pela grade do Diário do Professor",
      expectedVersion: row.serverGrade?.version ?? null,
      idempotencyKey: buildIdempotencyKey(
        userId, assignmentId, activeActivity.id, row.studentId, score, row.excused
      ),
    }));

    try {
      const result = await recordGradesBatch(payloadItems);
      const savedByStudent = new Map((result.saved || []).map((g) => [String(g.studentId), g]));
      const failedByStudent = new Map((result.failed || []).map((f) => [String(f.studentId), f]));

      savedByStudent.forEach((savedGrade, sid) => {
        removeDraft(sid);
        setRowStates((prev) => ({
          ...prev,
          [sid]: { syncState: "SYNCED", error: "", conflictServerGrade: null },
        }));
        onGradeSynced?.(savedGrade);
      });

      const serverSummaryErrors = [];
      for (const [sid, fail] of failedByStudent.entries()) {
        const targetRow = validItems.find((item) => item.row.sid === sid)?.row;
        if (fail.status === 409 && targetRow?.serverGrade?.id) {
          let latestServer = null;
          try {
            latestServer = await getGradeById(targetRow.serverGrade.id);
          } catch {
            latestServer = null;
          }
          setRowStates((prev) => ({
            ...prev,
            [sid]: {
              syncState: "CONFLICT",
              error: "Conflito de versão detectado. Escolha manter o servidor ou sobrescrever.",
              conflictServerGrade: latestServer,
            },
          }));
        } else {
          setRowStates((prev) => ({
            ...prev,
            [sid]: {
              syncState: "FAILED",
              error: fail.message || "Falha ao salvar esta nota. Tente reenviar.",
              conflictServerGrade: null,
            },
          }));
        }
        serverSummaryErrors.push({
          sid,
          studentName: targetRow?.studentName || `Estudante #${sid}`,
          message: fail.message || "Falha no envio.",
        });
      }

      setRecoveredCount(0);
      if (result.savedCount > 0) {
        setLastSavedAt(new Date());
      }
      if (result.failedCount === 0) {
        setBatchMessage(
          `${result.savedCount} nota(s) salva(s) às ${formatTime(new Date())}. Ainda não publicadas para estudantes e responsáveis.`
        );
      } else {
        setErrorSummary(serverSummaryErrors);
        setBatchError(
          `${result.savedCount} de ${result.totalCount} notas salvas. Revisar as ${result.failedCount} pendente(s) abaixo.`
        );
        setTimeout(() => errorSummaryRef.current?.focus(), 0);
      }
    } catch (err) {
      setBatchError(
        err.message || "Falha na comunicação ao enviar o lote. Suas edições locais permanecem preservadas."
      );
    } finally {
      setSavingBatch(false);
    }
  }

  function handleKeepServerValue(row) {
    removeDraft(row.sid);
    if (row.conflictServerGrade) {
      onGradeSynced?.(row.conflictServerGrade);
    }
    setRowStates((prev) => ({
      ...prev,
      [row.sid]: { syncState: "SYNCED", error: "", conflictServerGrade: null },
    }));
    setBatchMessage(`Valor do servidor mantido para ${row.studentName}.`);
  }

  async function handleOverwriteWithMyValue(row) {
    const latestVersion = row.conflictServerGrade?.version;
    const ok = await saveSingleRow(row, { forceVersion: latestVersion });
    if (ok) {
      setBatchMessage(`Conflito conciliado e nota salva para ${row.studentName}.`);
    }
  }

  const publishableDraftRows = useMemo(
    () => rows.filter((r) => r.serverGrade && r.serverGrade.status === "DRAFT" && r.syncState === "SYNCED"),
    [rows]
  );

  async function handleConfirmPublish() {
    setPublishing(true);
    setBatchMessage("");
    setBatchError("");
    let published = 0;
    let failed = 0;

    for (const row of publishableDraftRows) {
      const ok = await saveSingleRow(row, { targetStatus: "PUBLISHED" });
      if (ok) published++;
      else failed++;
    }

    setPublishing(false);
    setPublishDialogOpen(false);
    if (failed === 0) {
      setBatchMessage(`${published} nota(s) publicada(s). Estudantes e responsáveis ativos já podem visualizá-las.`);
    } else {
      setBatchError(`${published} publicada(s), ${failed} com falha. Revise as linhas destacadas.`);
    }
  }

  function handlePreviewPaste() {
    const result = parseBatchPaste(pasteText, rows, {
      overwriteExisting: pasteOverwrite,
      maxScore: activeActivity?.maxScore ?? 10,
    });
    setPastePreview(result);
  }

  function handleApplyPaste() {
    if (!pastePreview || pastePreview.matched.length === 0) return;
    const nextDrafts = { ...draftEntries };
    const nextStates = { ...rowStates };
    pastePreview.matched.forEach((item) => {
      nextDrafts[item.sid] = item.scoreRaw;
      nextStates[item.sid] = { syncState: "PENDING_DRAFT", error: "", conflictServerGrade: null };
    });
    setDraftEntries(nextDrafts);
    setRowStates(nextStates);
    saveScopedDrafts(getLocalStorageSafe(sharedDevice), userId, assignmentId, effectiveActivityId, nextDrafts);
    setBatchMessage(`${pastePreview.matched.length} nota(s) preenchida(s) em memória pela matrícula. Revise e clique em Salvar.`);
    setPastePreview(null);
    setPasteText("");
  }

  function handleCellKeyDown(event, index) {
    if (event.key === "ArrowDown" || event.key === "Enter") {
      event.preventDefault();
      const nextRow = rows[index + 1];
      if (nextRow) {
        inputRefs.current[nextRow.sid]?.focus();
        inputRefs.current[nextRow.sid]?.select?.();
      }
    } else if (event.key === "ArrowUp") {
      event.preventDefault();
      const prevRow = rows[index - 1];
      if (prevRow) {
        inputRefs.current[prevRow.sid]?.focus();
        inputRefs.current[prevRow.sid]?.select?.();
      }
    }
  }

  const isShared = sharedDevice || isSharedDeviceMode();

  return (
    <section aria-label="Grade de lançamento de notas por teclado">
      <div className="card" style={{ marginBottom: 18 }}>
        <div className="workspace-switcher-row" style={{ marginBottom: 12 }}>
          <label htmlFor="grid-activity-select" className="workspace-switcher-label">
            Avaliação Ativa ({activeContext.subjectLabel})
            <select
              id="grid-activity-select"
              aria-label="Avaliação ativa"
              value={effectiveActivityId}
              onChange={(e) => onSelectActivity(e.target.value)}
            >
              {activeActivities.map((act) => (
                <option key={act.id} value={String(act.id)}>
                  {act.title} ({act.type} · máx. {formatScore(act.maxScore)} · data {act.dueDate})
                </option>
              ))}
            </select>
          </label>
          <div className="actions">
            <button
              type="button"
              className="button"
              disabled={savingBatch || (summary.pendingSyncCount === 0 && summary.failedCount === 0)}
              onClick={handleSaveAllPending}
            >
              {savingBatch
                ? "Salvando lote…"
                : `Salvar rascunho (${summary.pendingSyncCount + summary.failedCount})`}
            </button>
            <button
              type="button"
              className="button secondary"
              disabled={publishing || publishableDraftRows.length === 0 || hasUnsavedWork}
              onClick={() => setPublishDialogOpen(true)}
            >
              Publicar notas ({publishableDraftRows.length})
            </button>
          </div>
        </div>

        {/* 4 contadores explícitos de persistência (H1 — Visibilidade do status do sistema) */}
        <div className="actions" role="status" aria-label="Resumo de persistência das notas" style={{ marginBottom: 10 }}>
          <span className="badge badge-warn">Alterações em memória: {summary.pendingSyncCount}</span>
          <span className="badge">Salvas (rascunho): {summary.draftCount}</span>
          <span className="badge badge-good">Publicadas: {summary.publishedCount}</span>
          <span className={`badge ${summary.failedCount + summary.conflictCount > 0 ? "badge-danger" : "badge-muted"}`}>
            Falhas / Conflitos: {summary.failedCount + summary.conflictCount}
          </span>
          {lastSavedAt && <span className="hint">Última confirmação às {formatTime(lastSavedAt)}</span>}
        </div>

        <p className="hint" style={{ margin: 0 }}>
          Teclado: pressione <strong>Enter</strong> ou <strong>↑</strong> / <strong>↓</strong> para avançar entre estudantes.
          Em branco = pendente (—); <code>0</code> = nota zero; <strong>Disp.</strong> = ausência justificada (não entra na média). Média provisória:{" "}
          <strong>{formatScore(summary.provisionalMean)}</strong> (Lançadas: {summary.gradedCount}, Pendentes: {summary.missingCount}, Zeros: {summary.zeroCount}).
        </p>

        {isShared && (
          <p className="workspace-dirty-banner" role="status" style={{ marginTop: 10, marginBottom: 0 }}>
            <strong>Computador compartilhado ativo:</strong> nenhum rascunho é gravado neste navegador. Salve antes de fechar a aba.
          </p>
        )}

        {recoveredCount > 0 && !isShared && (
          <div className="workspace-dirty-banner" role="status" style={{ display: "flex", justifyContent: "space-between", alignItems: "center", flexWrap: "wrap", gap: 10 }}>
            <span>
              Recuperamos {recoveredCount} rascunho(s) não salvo(s) neste navegador para {activeActivity?.title}. Revise e salve para confirmar no servidor.
            </span>
            <button type="button" className="button secondary" onClick={handleDiscardAllLocalDrafts}>
              Descartar rascunhos locais
            </button>
          </div>
        )}

        {/* Resumo de erros focável (padrão GOV.UK) */}
        {errorSummary.length > 0 && (
          <div
            ref={errorSummaryRef}
            tabIndex={-1}
            role="alert"
            aria-labelledby="grade-error-summary-title"
            className="error"
            style={{ marginTop: 12 }}
          >
            <h3 id="grade-error-summary-title" style={{ margin: "0 0 8px", fontSize: "1rem" }}>
              Há {errorSummary.length} pendência(s) para corrigir antes de concluir o envio
            </h3>
            <ul style={{ margin: 0, paddingLeft: 20 }}>
              {errorSummary.map((item) => (
                <li key={item.sid}>
                  <a
                    href={`#score-${item.sid}`}
                    onClick={(e) => {
                      e.preventDefault();
                      inputRefs.current[item.sid]?.focus();
                      inputRefs.current[item.sid]?.select?.();
                    }}
                  >
                    <strong>{item.studentName}</strong>: {item.message}
                  </a>
                </li>
              ))}
            </ul>
          </div>
        )}

        {batchMessage && <p className="success" role="status" style={{ marginTop: 12, marginBottom: 0 }}>{batchMessage}</p>}
        {batchError && <p className="error" role="alert" style={{ marginTop: 12, marginBottom: 0 }}>{batchError}</p>}

        {/* Colagem em lote por matrícula (P2) */}
        <details style={{ marginTop: 14 }}>
          <summary style={{ cursor: "pointer", fontWeight: 600 }}>
            Colar notas em lote por matrícula (CSV / planilha)
          </summary>
          <div style={{ marginTop: 10 }}>
            <label style={{ display: "block", marginBottom: 8 }}>
              Cole uma linha por estudante no formato <code>MATRICULA;NOTA</code> ou separado por TAB/espaço:
              <textarea
                rows={4}
                value={pasteText}
                onChange={(e) => { setPasteText(e.target.value); setPastePreview(null); }}
                placeholder={"2026-001;8,5\n2026-002;7,0"}
              />
            </label>
            <label style={{ display: "flex", alignItems: "center", gap: 8, marginBottom: 10 }}>
              <input
                type="checkbox"
                checked={pasteOverwrite}
                onChange={(e) => { setPasteOverwrite(e.target.checked); setPastePreview(null); }}
                style={{ width: "auto" }}
              />
              <span>Sobrescrever notas já preenchidas (por padrão, preenche apenas campos vazios)</span>
            </label>
            <div className="actions">
              <button type="button" className="button secondary" onClick={handlePreviewPaste} disabled={!pasteText.trim()}>
                Visualizar prévia da colagem
              </button>
              {pastePreview && pastePreview.matched.length > 0 && (
                <button type="button" className="button" onClick={handleApplyPaste}>
                  Aplicar {pastePreview.matched.length} nota(s) em memória
                </button>
              )}
            </div>
            {pastePreview && (
              <p className="hint" role="status" style={{ marginTop: 8 }}>
                Correspondências válidas: <strong>{pastePreview.matched.length}</strong> · Mantidos (já preenchidos):{" "}
                <strong>{pastePreview.skippedExisting.length}</strong> · Duplicados ignorados:{" "}
                <strong>{pastePreview.duplicates.length}</strong> · Matrículas não encontradas:{" "}
                <strong>{pastePreview.unmatched.length}</strong> · Notas inválidas:{" "}
                <strong>{pastePreview.invalid.length}</strong>.
              </p>
            )}
          </div>
        </details>
      </div>

      {publishDialogOpen && (
        <div className="workspace-dialog-backdrop" role="dialog" aria-modal="true" aria-labelledby="publish-dialog-title">
          <div className="card workspace-dialog">
            <h2 id="publish-dialog-title">Publicar notas de {activeActivity?.title}?</h2>
            <p>
              Você está prestes a publicar <strong>{publishableDraftRows.length}</strong> nota(s) salva(s) em rascunho em{" "}
              <strong>{activeContext.optionLabel}</strong>.
            </p>
            <p className="hint">
              Notas publicadas passam a aparecer no boletim do estudante e dos responsáveis ativos. Campos em branco ({summary.missingCount}) permanecem pendentes.
            </p>
            <div className="actions">
              <button
                ref={confirmPublishRef}
                type="button"
                className="button"
                disabled={publishing}
                onClick={handleConfirmPublish}
              >
                {publishing ? "Publicando…" : `Confirmar publicação (${publishableDraftRows.length})`}
              </button>
              <button
                type="button"
                className="button secondary"
                disabled={publishing}
                onClick={() => setPublishDialogOpen(false)}
              >
                Cancelar
              </button>
            </div>
          </div>
        </div>
      )}

      {rows.length === 0 ? (
        <p>Nenhum estudante ativo matriculado nesta turma e período.</p>
      ) : (
        <div className="table-container">
          <table className="students-table grade-grid-table">
            <thead>
              <tr>
                <th>Estudante</th>
                <th>Matrícula</th>
                <th>Nota (0 a {formatScore(activeActivity?.maxScore)})</th>
                <th>Disp.</th>
                <th>Persistência e Publicação</th>
                <th className="actions-column">Ação</th>
              </tr>
            </thead>
            <tbody>
              {rows.map((row, index) => (
                <tr key={row.sid}>
                  <td><strong>{row.studentName}</strong></td>
                  <td>{row.registration}</td>
                  <td>
                    <input
                      id={`score-${row.sid}`}
                      ref={(el) => { inputRefs.current[row.sid] = el; }}
                      type="text"
                      inputMode="decimal"
                      className="grade-grid-input"
                      aria-label={`Nota de ${row.studentName} em ${activeActivity?.title || "avaliação"} (0 a ${formatScore(activeActivity?.maxScore)})`}
                      aria-invalid={row.syncState === "FAILED" || row.syncState === "CONFLICT"}
                      placeholder={row.excused ? "Dispensado" : "—"}
                      disabled={row.excused}
                      value={row.excused ? "" : row.inputValue}
                      onChange={(e) => updateDraft(row.sid, e.target.value)}
                      onKeyDown={(e) => handleCellKeyDown(e, index)}
                    />
                    {row.error && (
                      <p className="field-error" role="alert" style={{ margin: "6px 0 0" }}>
                        {row.error}
                      </p>
                    )}
                    {row.syncState === "CONFLICT" && (
                      <div className="conflict-box" role="region" aria-label={`Conciliar conflito de versão para ${row.studentName}`}>
                        <p style={{ margin: "0 0 8px", fontSize: "0.86rem" }}>
                          No servidor:{" "}
                          <strong>
                            {formatScore(row.conflictServerGrade?.score)} ({row.conflictServerGrade?.status || "desconhecido"}, v{row.conflictServerGrade?.version ?? "?"})
                          </strong>{" "}
                          · Sua digitação: <strong>{row.inputValue === "" ? "—" : row.inputValue}</strong>
                        </p>
                        <div className="actions">
                          <button type="button" className="button secondary" onClick={() => handleKeepServerValue(row)}>
                            Manter servidor
                          </button>
                          <button type="button" className="button" onClick={() => handleOverwriteWithMyValue(row)}>
                            Salvar meu valor (v{row.conflictServerGrade?.version ?? "?"})
                          </button>
                        </div>
                      </div>
                    )}
                  </td>
                  <td>
                    <input
                      type="checkbox"
                      aria-label={`Marcar ausência justificada para ${row.studentName}`}
                      checked={row.excused}
                      onChange={(e) => toggleExcused(row.sid, e.target.checked)}
                      style={{ width: "auto" }}
                    />
                  </td>
                  <td>
                    <SyncBadge state={row.syncState} serverStatus={row.serverGrade?.status} excused={row.excused} />
                  </td>
                  <td className="actions-column">
                    <button
                      type="button"
                      className="button secondary"
                      disabled={row.syncState === "SAVING" || row.syncState === "CONFLICT" || (row.syncState === "SYNCED" && !row.hasDraft)}
                      onClick={async () => {
                        const ok = await saveSingleRow(row);
                        if (ok) {
                          setBatchMessage(`Nota salva para ${row.studentName}.`);
                        }
                      }}
                    >
                      {row.syncState === "FAILED" ? "Reenviar" : "Salvar"}
                    </button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </section>
  );
}

export default function ClassGradeGrid({
  userId,
  assignmentId,
  activeContext,
  roster,
  activities,
  grades,
  studentsLookup,
  passingScore = 6,
  sharedDevice = false,
  onDirtyChange,
  onGradeSynced,
}) {
  const activeActivities = useMemo(
    () => (activities || []).filter((a) => a.status !== "CANCELLED"),
    [activities]
  );

  const [selectedActivityId, setSelectedActivityId] = useState("");
  const effectiveActivityId =
    selectedActivityId && activeActivities.some((a) => String(a.id) === String(selectedActivityId))
      ? String(selectedActivityId)
      : activeActivities[0]
        ? String(activeActivities[0].id)
        : "";

  const activeActivity = useMemo(
    () => activeActivities.find((a) => String(a.id) === effectiveActivityId) || null,
    [activeActivities, effectiveActivityId]
  );

  const handleSelectActivity = useCallback((nextId) => {
    setSelectedActivityId(nextId);
  }, []);

  if (activeActivities.length === 0) {
    return (
      <section className="card">
        <h3>Nenhuma avaliação cadastrada ainda</h3>
        <p>Abra a aba <strong>Avaliações</strong> para criar um instrumento avaliativo antes de lançar notas.</p>
      </section>
    );
  }

  return (
    <ClassGradeGridBody
      key={`${userId}:${assignmentId}:${effectiveActivityId}`}
      userId={userId}
      assignmentId={assignmentId}
      activeContext={activeContext}
      activeActivities={activeActivities}
      effectiveActivityId={effectiveActivityId}
      activeActivity={activeActivity}
      onSelectActivity={handleSelectActivity}
      roster={roster}
      grades={grades}
      studentsLookup={studentsLookup}
      passingScore={passingScore}
      sharedDevice={sharedDevice}
      onDirtyChange={onDirtyChange}
      onGradeSynced={onGradeSynced}
    />
  );
}
