import { useRef } from "react";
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
  const { data, loading, error, refresh } = useResource(load);
  const unavailable = !loading && (error || !Array.isArray(data));
  return (
    <li>
      <Link className="orbit-row" to={path}>
        <span className="orbit-icon" aria-hidden="true">
          {title.slice(0, 2)}
        </span>
        <strong className="orbit-copy">{title}</strong>
        <span role="status" className="directory-value">
          {loading ? "…" : unavailable ? "Indisponível" : data.length}
        </span>
        <span aria-hidden="true">›</span>
      </Link>
      {unavailable && (
        <button
          type="button"
          className="button secondary"
          onClick={refresh}
          aria-label={"Tentar novamente · " + title}
        >
          Tentar novamente
        </button>
      )}
    </li>
  );
}

function ManagerHome() {
  const dialog = useRef(null);
  return (
    <section className="manager-home">
      <div className="home-heading">
        <h1>Painel de gestão</h1>
        <button
          className="button"
          type="button"
          aria-haspopup="dialog"
          onClick={() => dialog.current.showModal()}
        >
          <span aria-hidden="true">＋ </span>Novo cadastro
        </button>
        <dialog aria-labelledby="create-heading" ref={dialog}>
          <h2 id="create-heading">Novo cadastro</h2>
          <Link to="/students/new">Cadastrar estudante</Link>
          <Link to="/classrooms/new">Cadastrar turma</Link>
          <Link to="/teachers/new">Cadastrar docente</Link>
          <button
            type="button"
            className="button secondary"
            onClick={() => dialog.current.close()}
          >
            Fechar
          </button>
        </dialog>
      </div>
      <SupervisionPanel>
        <section className="directory">
          <h2>Visão geral da escola</h2>
          <ul className="orbit-list">
            <Summary title="Estudantes" path="/students" load={getStudents} />
            <Summary title="Turmas" path="/classrooms" load={getClassrooms} />
            <Summary title="Docentes" path="/teachers" load={getTeachers} />
          </ul>

          <div className="directory-tools">
            <Link to="/students/search">Buscar estudantes</Link>
            <Link to="/calendar">Calendário</Link>
          </div>
        </section>
      </SupervisionPanel>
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
  if (user.role === "MANAGER")
    return <ManagerHome key={user.id ?? user.email} />;
  if (["TEACHER", "STUDENT", "GUARDIAN"].includes(user.role)) {
    return <Portal key={user.id ?? user.email} role={user.role} />;
  }
  return <SignedOutHome />;
}
