import { useState } from "react";

const fold = (value) =>
  String(value ?? "")
    .normalize("NFD")
    .replace(/\p{M}/gu, "")
    .toLocaleLowerCase("pt-BR");
// The API supplies human-readable reasons with a variable count, not reason codes.
function category(reason) {
  if (reason.endsWith("sem chamada registrada")) return "Sem chamada";
  if (reason.endsWith("sem conteúdo registrado")) return "Sem conteúdo";
  if (reason.endsWith("abaixo da frequência mínima")) return "Frequência baixa";
  return reason;
}

function Assignment({ item }) {
  const [expanded, setExpanded] = useState(false);
  const {
    assignmentId,
    classroomLabel,
    subjectLabel,
    academicPeriodCode,
    teacherName,
    recordedPeriods,
    plannedPeriods,
    attentionReasons,
    diaryStatus,
  } = item;
  const id = "periods-" + assignmentId;
  return (
    <>
      <tr>
        <th scope="row">
          {classroomLabel || "Turma não informada"}
          <span>
            {subjectLabel || "—"} · {academicPeriodCode || "—"}
          </span>
        </th>
        <td>{teacherName || "Docente não informado"}</td>
        <td>
          {recordedPeriods ?? "—"} de {plannedPeriods ?? "—"} aulas
        </td>
        <td>
          {attentionReasons.length ? (
            attentionReasons.map((reason) => (
              <span key={reason} className="reason">
                {category(reason)}
              </span>
            ))
          ) : (
            <span className="clear">Sem pendências</span>
          )}
        </td>
        <td>
          <button
            type="button"
            aria-expanded={expanded}
            aria-controls={id}
            aria-label={"Detalhes de " + classroomLabel + " · " + subjectLabel}
            onClick={() => setExpanded(!expanded)}
          >
            {expanded ? "Ocultar" : "Detalhes"}
          </button>
        </td>
      </tr>
      <tr hidden={!expanded} id={id}>
        <td colSpan={5}>
          <strong>Diário · {diaryStatus || "—"}</strong>
          <p>
            Previstas: {plannedPeriods ?? "—"} · Registradas:{" "}
            {recordedPeriods ?? "—"} · Reposições: {item.makeupPeriods ?? "—"} ·
            Sem chamada: {item.unrecordedPeriods ?? "—"}
          </p>
          {attentionReasons.map((r) => (
            <p key={r}>{r}</p>
          ))}
        </td>
      </tr>
    </>
  );
}
export default function DiaryQueue({ data }) {
  const { items, assignmentsNeedingAttention: count } = data;
  const [pending, setPending] = useState(count > 0);
  const [query, setQuery] = useState("");
  const [reason, setReason] = useState("");
  const reasons = [
    ...new Set(items.flatMap((item) => item.attentionReasons.map(category))),
  ];
  const filter = reasons.includes(reason) ? reason : "";
  const normalizedQuery = fold(query.trim());
  const matches = items.filter(
    (item) =>
      (!pending || item.attentionReasons.length > 0) &&
      (!filter || item.attentionReasons.some((r) => category(r) === filter)) &&
      [item.teacherName, item.subjectLabel, item.classroomLabel].some((label) =>
        fold(label).includes(normalizedQuery),
      ),
  );
  return (
    <>
      <div className="diary-filters">
        <div>
          <button
            type="button"
            aria-pressed={pending}
            onClick={() => setPending(true)}
          >
            Pendentes ({count})
          </button>
          <button
            type="button"
            aria-pressed={!pending}
            onClick={() => setPending(false)}
          >
            Todos ({items.length})
          </button>
        </div>
        <input
          type="search"
          aria-label="Buscar turma, disciplina ou docente"
          placeholder="Turma, disciplina ou docente"
          value={query}
          onChange={(e) => setQuery(e.target.value)}
        />
        <select
          aria-label="Motivo"
          value={filter}
          onChange={(e) => setReason(e.target.value)}
        >
          <option value="">Todos os motivos</option>
          {reasons.map((r) => (
            <option key={r}>{r}</option>
          ))}
        </select>
      </div>
      {matches.length === 0 ? (
        <div role="status">
          Nenhum diário encontrado.{" "}
          <button
            type="button"
            onClick={() => {
              setQuery("");
              setReason("");
              setPending(false);
            }}
          >
            Limpar filtros
          </button>
        </div>
      ) : (
        <table className="diaries" aria-label="Atribuições docentes">
          <thead>
            <tr>
              {[
                "Turma e disciplina",
                "Docente",
                "Registradas",
                "Situação",
                "Detalhes",
              ].map((t) => (
                <th scope="col" key={t}>
                  {t}
                </th>
              ))}
            </tr>
          </thead>
          <tbody>
            {matches.map((item) => (
              <Assignment key={item.assignmentId} item={item} />
            ))}
          </tbody>
        </table>
      )}
    </>
  );
}
