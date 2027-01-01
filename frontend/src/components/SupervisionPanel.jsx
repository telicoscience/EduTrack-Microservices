import { useState, useEffect, useRef } from "react";
import { getSupervisionOverview } from "../api/ReportsApi";
import "./Supervision.css";

function valid(data) {
  if (!Array.isArray(data?.items)) return false;
  const { totalAssignments, assignmentsNeedingAttention, items } = data;
  return (
    totalAssignments === items.length &&
    items.every((item) => Array.isArray(item?.attentionReasons)) &&
    assignmentsNeedingAttention ===
      items.filter((item) => item.attentionReasons.length > 0).length &&
    typeof data.refreshedAt === "string" &&
    Number.isFinite(Date.parse(data.refreshedAt))
  );
}

function useOverview() {
  const [version, setVersion] = useState(0);
  const [result, setResult] = useState({});
  useEffect(() => {
    const controller = new AbortController();
    const { signal } = controller;
    async function load() {
      try {
        const data = await getSupervisionOverview({}, signal);
        if (signal.aborted) return;
        if (valid(data)) setResult({ data, version });
        else
          setResult((previous) => ({
            ...previous,
            version,
            error: "Indicadores inconsistentes.",
          }));
      } catch {
        if (!signal.aborted)
          setResult((previous) => ({
            ...previous,
            version,
            error: "Supervisão indisponível.",
          }));
      }
    }
    load();
    return () => controller.abort();
  }, [version]);
  return {
    ...result,
    loading: version !== result.version,
    refresh: () => setVersion((v) => v + 1),
  };
}

export default function SupervisionPanel({ children }) {
  const { data, error, loading, refresh } = useOverview();
  const queue = useRef(null);
  const total = data?.totalAssignments;
  const count = data?.assignmentsNeedingAttention;
  return (
    <>
      <div className="overview-grid">
        <section
          className="diary-overview"
          aria-label="Supervisão de carga horária somente leitura"
        >
          <h2>Supervisão dos diários</h2>
          <div role="status">
            {data &&
              (total === 0 ? (
                <p>Nenhuma atribuição docente ativa para supervisionar.</p>
              ) : (
                <>
                  <strong>
                    {count} <span>de {total}</span>
                  </strong>
                  <p>
                    {count === 0
                      ? "Nenhuma pendência"
                      : count === 1
                        ? "atribuição precisa de atenção"
                        : "atribuições precisam de atenção"}
                  </p>
                  <meter
                    aria-label="Atribuições com pendências"
                    min="0"
                    max={total}
                    value={count}
                  />
                </>
              ))}
            {loading && <p>Atualizando indicadores…</p>}
          </div>
          {!loading && error && (
            <p role="alert">
              {error} {data && "Exibindo dados desatualizados."}
            </p>
          )}
          {total > 0 && (
            <button type="button" onClick={() => queue.current.focus()}>
              {count ? "Ver pendências" : "Ver diários"} ↓
            </button>
          )}
        </section>
        {children}
      </div>
      <section className="diary-queue">
        <div className="queue-heading">
          <div>
            <h2 ref={queue} tabIndex={-1}>
              Diários de classe
            </h2>
            <p>Somente leitura · Todas as atribuições ativas</p>
            {data && (
              <p>
                Atualizado em{" "}
                <time dateTime={data.refreshedAt}>
                  {new Date(data.refreshedAt).toLocaleString("pt-BR")}
                </time>
              </p>
            )}
          </div>
          <button
            className="button secondary"
            type="button"
            disabled={loading}
            aria-label="Atualizar relatório (somente leitura)"
            onClick={refresh}
          >
            {loading ? "Atualizando…" : "Atualizar"}
          </button>
        </div>
        {total > 0 && (
          <div className="table-container">
            <table className="students-table">
              <thead>
                <tr>
                  <th>Turma e Disciplina</th>
                  <th>Docente</th>
                  <th>Previstas</th>
                  <th>Registradas</th>
                  <th>Reposições</th>
                  <th>Sem chamada</th>
                  <th>Status / Atenção</th>
                </tr>
              </thead>
              <tbody>
                {data.items.map((item) => (
                  <tr key={item.assignmentId}>
                    <td>
                      <strong>{item.classroomLabel}</strong>
                      <div className="hint">
                        {item.subjectLabel} · {item.academicPeriodCode}
                      </div>
                    </td>
                    <td>{item.teacherName}</td>
                    <td>{item.plannedPeriods}t</td>
                    <td>{item.recordedPeriods}t</td>
                    <td>{item.makeupPeriods}t</td>
                    <td>
                      <span
                        className={`badge ${item.unrecordedPeriods > 0 ? "badge-warn" : "badge-good"}`}
                      >
                        {item.unrecordedPeriods}t
                      </span>
                    </td>
                    <td>
                      <span className="badge">{item.diaryStatus}</span>
                      {item.attentionReasons?.length > 0 && (
                        <div className="hint" style={{ marginTop: 4 }}>
                          {item.attentionReasons.join(" · ")}
                        </div>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </section>
    </>
  );
}
