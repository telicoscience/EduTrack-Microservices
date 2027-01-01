import { useState } from "react";
import { Link } from "react-router-dom";
import "./SchoolReportCard.css";

/**
 * Shared read-only School Report Card component (#184).
 * Renders the exact same canonical data, column order, units, and legend on screen,
 * in A4 Print Preview, and in browser A4 print/PDF output.
 */
export default function SchoolReportCard({
  documentData,
  getSubjectHref = null,
  onSelectSubject = null,
  emptyMessage = "Nenhum resultado publicado ainda.",
}) {
  const [printPreview, setPrintPreview] = useState(false);

  if (!documentData || !documentData.valid) {
    return (
      <div className="orbit-alert orbit-alert-danger" role="alert">
        {documentData?.error || "Não foi possível montar o boletim escolar."}
      </div>
    );
  }

  const { header, termColumns, rows, legend, unitsLabel, notes, printDisclaimer } = documentData;

  function handlePrint() {
    if (typeof window !== "undefined" && typeof window.print === "function") {
      window.print();
    }
  }

  return (
    <div className="report-doc-shell">
      <div className="report-doc-toolbar no-print" role="region" aria-label="Ações de visualização e impressão do boletim">
        <span className="hint" style={{ margin: 0 }}>
          Mesmo conteúdo e ordem de colunas na tela e no documento impresso (A4).
        </span>
        <div className="report-doc-toolbar-actions">
          <button
            type="button"
            className={`button${printPreview ? "" : " secondary"}`}
            aria-pressed={printPreview}
            onClick={() => setPrintPreview((prev) => !prev)}
          >
            {printPreview ? "Sair da prévia A4" : "Prévia de impressão (A4)"}
          </button>
          <button
            type="button"
            className="button"
            onClick={handlePrint}
          >
            Imprimir
          </button>
        </div>
      </div>

      {printPreview && (
        <div className="report-doc-preview-banner no-print" role="status">
          Prévia de impressão em formato A4 — menus, botões e controles operacionais são removidos automaticamente ao imprimir.
        </div>
      )}

      <article
        className={`school-report-document${printPreview ? " report-doc-print-preview" : ""}`}
        aria-label={`Boletim escolar de ${header.studentName}`}
      >
        <header className="report-doc-header">
          <div className="report-doc-title-row">
            <p className="report-doc-school">{header.school}</p>
            <span className="report-doc-scope">{header.scopeLabel}</span>
          </div>

          <div className="report-doc-identity-box">
            <h2 className="report-doc-student-name">{header.studentName}</h2>
            <dl className="report-doc-meta-grid">
              <div>
                <dt>Matrícula</dt>
                <dd>{header.studentRegistration}</dd>
              </div>
              <div>
                <dt>Turma</dt>
                <dd>{header.classroom}</dd>
              </div>
              <div>
                <dt>Turno</dt>
                <dd>{header.shift}</dd>
              </div>
              <div>
                <dt>Ano letivo</dt>
                <dd>{header.academicYear}</dd>
              </div>
              <div>
                <dt>Data de publicação</dt>
                <dd>{header.publicationDate}</dd>
              </div>
              {header.overallAttendanceText && (
                <div>
                  <dt>Frequência geral</dt>
                  <dd>{header.overallAttendanceText}</dd>
                </div>
              )}
            </dl>
          </div>
        </header>

        <p className="report-doc-units">{unitsLabel}</p>

        {rows.length === 0 ? (
          <p className="orbit-state-empty" role="status">
            {emptyMessage}
          </p>
        ) : (
          <div
            className="report-doc-table-wrap"
            tabIndex={0}
            role="region"
            aria-label={`Tabela de notas do boletim de ${header.studentName}`}
          >
            <table className="report-doc-table">
              <caption>
                Boletim por disciplina — {header.studentName} ({header.academicYear})
              </caption>
              <thead>
                <tr>
                  <th scope="col">Disciplina</th>
                  {termColumns.map((col) => (
                    <th key={col.key || col.id} scope="col" title={col.name}>
                      {col.shortLabel}
                    </th>
                  ))}
                  <th scope="col">Média anual</th>
                  <th scope="col">Recuperação</th>
                  <th scope="col">Média final</th>
                  <th scope="col">Frequência</th>
                  <th scope="col">Situação</th>
                </tr>
              </thead>
              <tbody>
                {rows.map((row) => {
                  const href =
                    getSubjectHref && row.primaryEntryKey
                      ? getSubjectHref(row)
                      : null;

                  return (
                    <tr key={row.subjectId}>
                      <th scope="row">
                        {href ? (
                          <Link className="report-doc-subject-link" to={href}>
                            <span>{row.subjectName}</span>
                            <span className="report-doc-subject-cta no-print">
                              Ver avaliações e cálculo →
                            </span>
                          </Link>
                        ) : onSelectSubject && row.primaryEntryKey ? (
                          <button
                            type="button"
                            className="report-doc-subject-link"
                            style={{ background: "none", border: "none", padding: 0, textAlign: "left", cursor: "pointer", font: "inherit" }}
                            onClick={() => onSelectSubject(row)}
                          >
                            <span>{row.subjectName}</span>
                            <span className="report-doc-subject-cta no-print">
                              Ver cálculo →
                            </span>
                          </button>
                        ) : (
                          <span>{row.subjectName}</span>
                        )}
                      </th>

                      {row.termCells.map((cell) => {
                        const cellClass =
                          cell.kind === "ZERO"
                            ? "report-doc-cell-zero"
                            : cell.kind === "MISSING" || cell.kind === "UNPUBLISHED"
                              ? "report-doc-cell-muted"
                              : "";
                        return (
                          <td key={`${row.subjectId}-${cell.periodId}`} className={cellClass} title={cell.explanation}>
                            {cell.formatted}
                          </td>
                        );
                      })}

                      <td className={row.annualAverage === null ? "report-doc-cell-muted" : "report-doc-cell-strong"}>
                        {row.annualAverageText}
                      </td>
                      <td className={row.recoveryScore === null ? "report-doc-cell-muted" : ""}>
                        {row.recoveryText}
                      </td>
                      <td className={row.finalAverage === null ? "report-doc-cell-muted" : "report-doc-cell-strong"}>
                        {row.finalAverageText}
                      </td>
                      <td className={row.attendancePercentage === null ? "report-doc-cell-muted" : ""}>
                        {row.attendanceText}
                      </td>
                      <td>
                        <span className={`report-doc-situation report-doc-situation-${row.situation.tone}`}>
                          <span aria-hidden="true">{row.situation.symbol}</span>{" "}
                          <span>{row.situation.label}</span>
                        </span>
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        )}

        <footer className="report-doc-footer">
          <div className="report-doc-legend" role="note" aria-label="Legenda do boletim escolar">
            <strong>Legenda:</strong>
            {legend.map((item) => (
              <span key={item.code} className="report-doc-legend-item">
                <strong>{item.symbol}</strong> {item.label}
              </span>
            ))}
          </div>

          {notes.length > 0 && (
            <ul className="report-doc-notes">
              {notes.map((note, idx) => (
                <li key={idx}>{note}</li>
              ))}
            </ul>
          )}

          <p className="report-doc-disclaimer">{printDisclaimer}</p>
        </footer>
      </article>
    </div>
  );
}
