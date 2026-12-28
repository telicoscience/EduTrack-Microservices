import { Link, useSearchParams } from "react-router-dom";
import OrbitHeader from "../components/OrbitHeader";
import useResource from "../hooks/useResource";
import { getMyProfile, getMyDependents } from "../api/StudentsApi";
import { getMyTeachingAssignments, listSubjects, listPeriods } from "../api/AcademicApi";
import { getStudentReportCard } from "../api/GradesApi";

function Results({ resource, empty, children }) {
  if (resource.loading) return <p role="status">Carregando…</p>;
  if (resource.error) {
    return (
      <div role="alert">
        Não foi possível carregar estas informações.{" "}
        <button className="button" onClick={resource.refresh}>Tentar novamente</button>
      </div>
    );
  }
  if (!resource.data?.length) return <p role="status">{empty}</p>;
  return <ul className="orbit-list">{children}</ul>;
}

function Entry({ title, description, to, children }) {
  const Tag = to ? Link : "div";
  return (
    <li>
      <Tag className="orbit-row" to={to}>
        <span aria-hidden="true" className="orbit-icon">{title.slice(0, 2)}</span>
        <span className="orbit-copy"><strong>{title}</strong><small>{description}</small></span>
        {children}
      </Tag>
    </li>
  );
}

function Classes() {
  const classes = useResource(getMyTeachingAssignments);
  return (
    <>
      <OrbitHeader role="Professor" title="Minhas Turmas" subtitle="Escolha uma turma para lançar notas, frequência ou conteúdos." />
      <h2>Turmas atribuídas</h2>
      <Results resource={classes} empty="Nenhuma turma ativa atribuída ainda. Procure a direção escolar.">
        {classes.data?.map(a => {
          const name = [a.classroomGrade, a.classroomName].filter(Boolean).join(" ") || `Turma #${a.classroomId}`;
          const title = name + " · " + (a.subjectName || `Disciplina #${a.subjectId}`);
          const info = [a.schoolCode, a.classroomShift, a.academicPeriodName, a.schoolYear].filter(Boolean).join(" · ");
          return (
            <Entry key={a.id} title={title} description={info}>
              <span className="orbit-actions">
                <Link aria-label={`Frequência de ${title} · ${info}`} to={`/workspace/${a.id}?module=attendance`}>Frequência</Link>
                <Link aria-label={`Notas de ${title} · ${info}`} to={`/workspace/${a.id}?module=grades`}>Notas →</Link>
              </span>
            </Entry>
          );
        })}
      </Results>
    </>
  );
}

async function loadReport(id, signal) {
  const [report, subjects, periods] = await Promise.all([
    getStudentReportCard(id, { publishedOnly: true }, signal),
    listSubjects(signal).catch(() => []),
    listPeriods(signal).catch(() => []),
  ]);
  if (String(report.studentId) !== String(id) || !report.publishedOnly) throw new Error("Boletim incompatível com o estudante selecionado.");
  return report.subjects.map(s => ({
    ...s,
    key: [s.classroomId, s.subjectId, s.academicPeriodId].join("-"),
    name: subjects.find(item => item.id === s.subjectId)?.name || `Disciplina #${s.subjectId}`,
    period: periods.find(item => item.id === s.academicPeriodId)?.name || `Período #${s.academicPeriodId}`,
    grades: s.grades.filter(g => g.status === "PUBLISHED" && String(g.studentId) === String(id)),
  }));
}

const score = value =>
  value == null ? "Pendente" : Number(value).toLocaleString("pt-BR", { minimumFractionDigits: 1, maximumFractionDigits: 2 });

function AverageMeter({ entry }) {
  const max = entry.grades[0]?.activityMaxScore;
  if (!max || entry.finalAverage == null || entry.finalAverage > max ||
      entry.grades.some(g => g.activityMaxScore !== max)) return null;
  return <meter aria-label={`Média em relação ao máximo de ${max}`} max={max} value={entry.finalAverage} />;
}

function FormulaExplanation({ subject }) {
  const regularGrades = (subject.grades || []).filter((g) => g.activityType !== "RECOVERY" && !g.excused && g.score != null);
  const excusedGrades = (subject.grades || []).filter((g) => g.excused);
  const isWeighted = subject.policy?.averageStrategy !== "ARITHMETIC_AVERAGE";
  const weightSum = regularGrades.reduce((acc, g) => acc + Number(g.activityWeight || 1), 0);

  return (
    <details className="card" style={{ marginBottom: 16 }}>
      <summary style={{ cursor: "pointer", fontWeight: 700 }}>
        Como minha média foi calculada?
      </summary>
      <div style={{ marginTop: 10 }}>
        <p style={{ marginTop: 0 }}>
          Política aplicada: <strong>{subject.policy?.name || subject.policy?.code || "Padrão escolar"}</strong> (nota mínima para aprovação:{" "}
          <strong>{score(subject.policy?.passingScore)}</strong>, estratégia:{" "}
          <strong>{isWeighted ? "Média ponderada" : "Média aritmética"}</strong>).
        </p>
        {regularGrades.length > 0 ? (
          <p>
            Substituição dos valores publicados:{" "}
            <code>
              {isWeighted
                ? `(${regularGrades.map((g) => `${score(g.score)} × ${g.activityWeight ?? 1}`).join(" + ")}) ÷ ${weightSum} = ${score(subject.regularAverage)}`
                : `(${regularGrades.map((g) => score(g.score)).join(" + ")}) ÷ ${regularGrades.length} = ${score(subject.regularAverage)}`}
            </code>
          </p>
        ) : (
          <p>Ainda não há avaliações regulares publicadas com nota para calcular a média.</p>
        )}
        {subject.recoveryScore != null && (
          <p>
            Recuperação publicada: <strong>{score(subject.recoveryScore)}</strong> → Média final:{" "}
            <strong>{score(subject.finalAverage)}</strong> ({subject.policy?.recoveryStrategy}).
          </p>
        )}
        {excusedGrades.length > 0 && (
          <p className="hint">
            {excusedGrades.length} avaliação(ões) com ausência justificada (<em>Dispensado</em>) não penalizam nem entram no denominador da média.
          </p>
        )}
        <p className="hint" style={{ marginBottom: 0 }}>
          Apenas notas <strong>publicadas</strong> pelo docente entram neste boletim. Rascunhos em lançamento não ficam visíveis aqui.
        </p>
      </div>
    </details>
  );
}

function Report({ id, name, family }) {
  const report = useResource(loadReport, id);
  const [params] = useSearchParams();
  const key = params.get("entry");
  const subject = report.data?.find(s => s.key === key);
  const home = family ? "/?student=" + id : "/";
  const title = family ? name : "Minhas Notas";
  return (
    <>
      <OrbitHeader
        role={family ? "Responsável" : "Estudante"}
        title={subject?.name ?? title}
        subtitle={subject ? name + " · " + subject.period : family ? "Resultados publicados" : name + " · Resultados publicados"}
      />
      {family && <Link to="/">← Meus Dependentes</Link>}
      {key && <Link className="orbit-back" to={home}>← Voltar ao boletim</Link>}
      {subject ? (
        <>
          <div className="page-header"><h2>Avaliações</h2><strong>Média {score(subject.finalAverage)}</strong></div>
          {subject.recoveryScore != null && (
            <p>Média regular {score(subject.regularAverage)} · Recuperação {score(subject.recoveryScore)}</p>
          )}
          <FormulaExplanation subject={subject} />
          <Results resource={{ data: subject.grades }} empty="Nenhuma avaliação publicada ainda.">
            {subject.grades.map(g => (
              <Entry
                key={g.id}
                title={g.activityTitle || "Avaliação"}
                description={[`Peso ${g.activityWeight ?? "—"}`, g.excused ? "Ausência justificada (dispensado)" : null, g.feedback].filter(Boolean).join(" · ")}
              >
                <strong>{g.excused ? "Dispensado" : `${score(g.score)} / ${g.activityMaxScore ?? "—"}`}</strong>
              </Entry>
            ))}
          </Results>
        </>
      ) : (
        <>
          <h2>Disciplinas</h2>
          {key && report.data && <p role="alert">Esta disciplina não está disponível.</p>}
          <Results resource={report} empty="Nenhum resultado publicado ainda.">
            {report.data?.map(s => (
              <Entry key={s.key} title={s.name} description={s.period} to={home + (family ? "&" : "?") + "entry=" + s.key}>
                <AverageMeter entry={s} />
                <strong className="orbit-score">{score(s.finalAverage)} →</strong>
              </Entry>
            ))}
          </Results>
        </>
      )}
    </>
  );
}

async function getReaders(signal) {
  const links = await getMyDependents(signal);
  return links.filter(link => link.status === "ACTIVE");
}

async function getSelf(signal) {
  const profile = await getMyProfile(signal);
  return [{ studentId: profile.id, studentName: profile.name }];
}

function Readers({ family }) {
  const [params] = useSearchParams();
  const users = useResource(family ? getReaders : getSelf);
  const selected = params.get("student");
  const student = users.data?.find(s => !family || String(s.studentId) === selected);
  if (student) return <Report key={student.studentId} id={student.studentId} name={student.studentName} family={family} />;
  return (
    <>
      <OrbitHeader
        role={family ? "Responsável" : "Estudante"}
        title={family ? "Meus Dependentes" : "Minhas Notas"}
        subtitle={family ? "Escolha um estudante vinculado para consultar o boletim publicado." : "Resultados publicados"}
      />
      {family && <h2>Estudantes vinculados</h2>}
      {family && selected && users.data && <p role="alert">Este estudante não está disponível.</p>}
      <Results resource={users} empty="Nenhum perfil de estudante ativo vinculado. Procure a direção escolar.">
        {users.data?.map(s => (
          <Entry key={s.studentId} title={s.studentName} description={s.studentRegistration} to={`/?student=${s.studentId}`}>
            <span className="orbit-cta">Ver boletim →</span>
          </Entry>
        ))}
      </Results>
    </>
  );
}

export default function Portal({ role }) {
  return <section className="orbit-portal">{role === "TEACHER" ? <Classes /> : <Readers family={role === "GUARDIAN"} />}</section>;
}
