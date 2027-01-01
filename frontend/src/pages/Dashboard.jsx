import OrbitHeader from "../components/OrbitHeader";
import { getTeachers } from "../api/AcademicApi";
import SupervisionPanel from "../components/SupervisionPanel";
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
        <span className="orbit-icon" aria-hidden="true">
          {title.slice(0, 2)}
        </span>
        <span className="orbit-copy">
          <strong>{title}</strong>
          <small role="status">
            {loading
              ? "Verificando…"
              : error
                ? "API indisponível"
                : "API online"}
          </small>
        </span>
        <strong className="orbit-score">{data?.length ?? "—"} →</strong>
      </Link>
    </li>
  );
}

function ManagerHome() {
  return (
    <section className="manager-home">
      <h1>Painel de gestão</h1>
      <SupervisionPanel>
        <section className="directory">
          <h2>Visão geral da escola</h2>
          <ul className="orbit-list">
            <Summary title="Estudantes" path="/students" load={getStudents} />
            <Summary title="Turmas" path="/classrooms" load={getClassrooms} />
            <Summary title="Docentes" path="/teachers" load={getTeachers} />
          </ul>
        </section>
      </SupervisionPanel>
      <section>
        <h2>Ações rápidas</h2>
        <div className="school-shortcuts">
          <Link className="button" to="/students/new">
            Cadastrar Estudante
          </Link>
          <Link className="button secondary" to="/classrooms/new">
            Cadastrar Turma
          </Link>
          <Link className="button secondary" to="/teachers/new">
            Cadastrar Docente
          </Link>
          <Link className="button secondary" to="/students/search">
            Buscar Estudantes
          </Link>
          <Link className="button secondary" to="/calendar">
            Abrir Calendário
          </Link>
        </div>
      </section>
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
        <p>
          Gerencie turmas, lance frequência e notas ou consulte boletins
          publicados com sua conta escolar.
        </p>
        <Link className="button" to="/login">
          Entrar no Boletim+
        </Link>
      </div>
    </section>
  );
}

export default function Dashboard() {
  const { user } = useAuth();

  if (!user) return <SignedOutHome />;
  if (user.role === "MANAGER") return <ManagerHome key={user.id ?? user.email} />;
  if (["TEACHER", "STUDENT", "GUARDIAN"].includes(user.role)) {
    return <Portal key={user.id ?? user.email} role={user.role} />;
  }
  return <SignedOutHome />;
}
