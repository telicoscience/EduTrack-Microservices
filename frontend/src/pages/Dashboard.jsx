import OrbitHeader from "../components/OrbitHeader";
import { getTeachers } from "../api/AcademicApi";
import { getSupervisionOverview } from "../api/ReportsApi";
import Portal from "./Portal";
import { Link } from "react-router-dom";
import { getStudents } from "../api/StudentsApi";
import { getClassrooms } from "../api/ClassroomsApi";

import useResource from "../hooks/useResource";
import { useAuth } from "../context/useAuth";

function Summary({ title, path, load }) {
  const { data, loading, error } = useResource(load);
  return (
    <li>
      <Link className="orbit-row" to={path}>
        <span className="orbit-icon" aria-hidden="true">{title.slice(0, 2)}</span>
        <span className="orbit-copy">
          <strong>{title}</strong>
          <small role="status">{loading ? "Verificando…" : error ? "API indisponível" : "API online"}</small>
        </span>
        <strong className="orbit-score">{data?.length ?? "—"} →</strong>
      </Link>
    </li>
  );
}

function SupervisionPanel() {
  const supervision = useResource(getSupervisionOverview);

  return (
    <section className="card" style={{ marginTop: 24 }} aria-label="Supervisão de carga horária somente leitura">
      <div className="page-header" style={{ marginBottom: 12 }}>
        <div>
          <h2>Quais turmas precisam de atenção hoje? (Supervisão)</h2>
          <p className="hint" style={{ margin: 0 }}>
            Consulta estritamente <strong>somente leitura</strong>: atualizar este relatório nunca grava nem altera chamadas no diário docente.
          </p>
        </div>
        <button
          type="button"
          className="button secondary"
          disabled={supervision.loading}
          onClick={supervision.refresh}
        >
          {supervision.loading ? "Atualizando…" : "Atualizar relatório (somente leitura)"}
        </button>
      </div>

      {supervision.loading && <p role="status">Carregando indicadores de supervisão…</p>}
      {supervision.error && (
        <p className="error" role="alert">Não foi possível carregar a supervisão: {supervision.error}</p>
      )}
      {supervision.data && !supervision.loading && (
        <>
          <p className="hint" role="status" style={{ marginTop: 0 }}>
            Turmas monitoradas: <strong>{supervision.data.totalAssignments}</strong> · Com pontos de atenção:{" "}
            <strong>{supervision.data.assignmentsNeedingAttention}</strong> · Atualizado em{" "}
            <strong>{new Date(supervision.data.refreshedAt).toLocaleTimeString("pt-BR")}</strong>.
          </p>
          {supervision.data.items.length === 0 ? (
            <p>Nenhuma atribuição docente ativa para supervisionar.</p>
          ) : (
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
                  {supervision.data.items.map((item) => (
                    <tr key={item.assignmentId}>
                      <td>
                        <strong>{item.classroomLabel}</strong>
                        <div className="hint">{item.subjectLabel} · {item.academicPeriodCode}</div>
                      </td>
                      <td>{item.teacherName}</td>
                      <td>{item.plannedPeriods}t</td>
                      <td>{item.recordedPeriods}t</td>
                      <td>{item.makeupPeriods}t</td>
                      <td>
                        <span className={`badge ${item.unrecordedPeriods > 0 ? "badge-warn" : "badge-good"}`}>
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
        </>
      )}
    </section>
  );
}

function ManagerHome() {
  return (
    <section>
      <OrbitHeader
        role="Direção escolar"
        title="Painel de Gestão"
        subtitle="Acompanhe turmas, cadastros, calendário escolar e supervisão de carga horária."
      />
      <div className="school-overview">
        <section>
          <h2>Visão geral da escola</h2>
          <ul className="orbit-list">
            <Summary title="Estudantes" path="/students" load={getStudents} />
            <Summary title="Turmas" path="/classrooms" load={getClassrooms} />
            <Summary title="Docentes" path="/teachers" load={getTeachers} />
          </ul>
        </section>
        <section>
          <h2>Ações rápidas</h2>
          <div className="school-shortcuts">
            <Link className="button" to="/students/new">Cadastrar Estudante</Link>
            <Link className="button secondary" to="/classrooms/new">Cadastrar Turma</Link>
            <Link className="button secondary" to="/teachers/new">Cadastrar Docente</Link>
            <Link className="button secondary" to="/students/search">Buscar Estudantes</Link>
            <Link className="button secondary" to="/calendar">Abrir Calendário</Link>
          </div>
        </section>
      </div>
      <SupervisionPanel />
    </section>
  );
}

function SignedOutHome() {
  return (
    <section className="access-layout">
      <OrbitHeader
        title="Boas-vindas ao Boletim+"
        role="Portal escolar"
        subtitle="Diário escolar, notas, frequência e supervisão em um só lugar."
      />
      <div className="access-form">
        <h2>Seu ambiente escolar unificado</h2>
        <p>Gerencie turmas, lance frequência e notas ou consulte boletins publicados com sua conta escolar.</p>
        <Link className="button" to="/login">Entrar no Boletim+</Link>
      </div>
    </section>
  );
}

export default function Dashboard() {
  const { user } = useAuth();

  if (!user) return <SignedOutHome />;
  if (user.role === "MANAGER") return <ManagerHome />;
  if (["TEACHER", "STUDENT", "GUARDIAN"].includes(user.role)) {
    return <Portal key={user.id ?? user.email} role={user.role} />;
  }
  return <SignedOutHome />;
}
