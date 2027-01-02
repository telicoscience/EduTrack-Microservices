export const MANAGER_ONLY_PREFIXES = [
  "/students/new",
  "/students/search",
  "/classrooms/new",
  "/teachers",
  "/subjects",
  "/academic-periods",
];

export function isManagerOnlyPath(pathname = "") {
  if (!pathname) return false;
  if (MANAGER_ONLY_PREFIXES.some((prefix) => pathname === prefix || pathname.startsWith(`${prefix}/`))) {
    return true;
  }
  return /^\/(students|classrooms)\/\d+\/edit$/.test(pathname) || /^\/classrooms\/\d+$/.test(pathname);
}

export function getNavigationItems(role, t = null) {
  const tr = (key, fallback) => (typeof t === "function" ? t(key) : fallback);
  switch (role) {
    case "MANAGER":
      return [
        { group: "", to: "/", label: tr("nav.dashboard", "Painel"), end: true },
        { group: tr("nav.group.academic", "Escola"), to: "/students", label: tr("nav.students", "Estudantes"), end: true },
        { group: tr("nav.group.academic", "Escola"), to: "/classrooms", label: tr("nav.classrooms", "Turmas") },
        { group: tr("nav.group.academic", "Escola"), to: "/teachers", label: tr("nav.teachers", "Docentes") },
        { group: tr("nav.group.academic", "Escola"), to: "/subjects", label: tr("nav.subjects", "Disciplinas") },
        { group: tr("nav.group.academic", "Escola"), to: "/academic-periods", label: tr("nav.academicPeriods", "Períodos Letivos") },
        { group: tr("nav.group.monitoring", "Acadêmico"), to: "/calendar", label: tr("nav.calendar", "Calendário") },
        { group: tr("nav.group.monitoring", "Acadêmico"), to: "/gradebook", label: tr("nav.gradebook", "Boletim") },
        { group: tr("nav.group.monitoring", "Acadêmico"), to: "/analytics", label: tr("nav.analytics", "Indicadores") },
        { group: tr("nav.group.academic", "Escola"), to: "/students/search", label: tr("nav.searchStudents", "Buscar estudantes") },
        { group: tr("nav.group.system", "Sistema"), to: "/api-status", label: tr("nav.apiStatus", "Status das APIs") },
      ];
    case "TEACHER":
      return [
        { to: "/", label: tr("nav.workspace", "Minhas Turmas"), end: true },
        { to: "/analytics", label: tr("nav.analytics", "Indicadores") },
        { to: "/calendar", label: tr("nav.calendar", "Calendário") },
        { to: "/gradebook", label: tr("nav.gradebook", "Boletim") },
      ];
    case "STUDENT":
    case "GUARDIAN":
      return [
        {
          to: "/",
          label: role === "STUDENT"
            ? tr("nav.reportCard", "Minhas Notas")
            : tr("nav.guardianPortal", "Meus Dependentes"),
          end: true,
        },
        { to: "/analytics", label: tr("nav.analytics", "Indicadores") },
      ];
    default:
      return [];
  }
}

export function getRouteTitle(pathname, role, t = null) {
  const tr = (key, fallback) => (typeof t === "function" ? t(key) : fallback);
  if (pathname === "/" || (pathname === "/gradebook" && ["STUDENT", "GUARDIAN"].includes(role))) {
    if (role === "MANAGER") return tr("nav.dashboard", "Painel de Supervisão e Gestão");
    if (role === "TEACHER") return tr("nav.workspace", "Minhas Turmas");
    if (role === "STUDENT") return tr("nav.reportCard", "Minhas Notas");
    if (role === "GUARDIAN") return tr("nav.guardianPortal", "Meus Dependentes");
    return tr("nav.home", "Boas-vindas");
  }
  if (pathname === "/login") return tr("common.signIn", "Entrar");
  if (pathname === "/students") return tr("nav.students", "Estudantes");
  if (pathname === "/students/new") return "Cadastrar Estudante";
  if (pathname === "/students/search") return tr("nav.searchStudents", "Buscar Estudantes");
  if (/^\/students\/\d+\/edit$/.test(pathname)) return "Editar Estudante";
  if (/^\/students\/\d+$/.test(pathname)) return "Detalhes do Estudante";
  if (pathname === "/classrooms") return tr("nav.classrooms", "Turmas");
  if (pathname === "/classrooms/new") return "Cadastrar Turma";
  if (/^\/classrooms\/\d+\/edit$/.test(pathname)) return "Editar Turma";
  if (/^\/classrooms\/\d+$/.test(pathname)) return "Detalhes da Turma";
  if (pathname === "/teachers") return tr("nav.teachers", "Docentes");
  if (pathname === "/teachers/new") return "Cadastrar Docente";
  if (pathname === "/subjects") return tr("nav.subjects", "Disciplinas");
  if (pathname === "/academic-periods") return tr("nav.academicPeriods", "Períodos Letivos");
  if (pathname === "/workspace" || /^\/workspace\/\d+$/.test(pathname)) return tr("workspace.title", "Diário do Professor");
  if (pathname === "/calendar") return tr("nav.calendar", "Calendário Escolar e Reposições");
  if (pathname === "/gradebook") return tr("nav.gradebook", "Boletim e Notas");
  if (pathname === "/analytics") return tr("nav.analytics", "Indicadores de Aprendizagem");
  if (pathname === "/api-status") return tr("nav.apiStatus", "Status das APIs");
  return tr("common.brand", "Boletim+");
}

export function getSafeReturnPath(fromPath, role) {
  if (!fromPath || typeof fromPath !== "string" || !fromPath.startsWith("/") || fromPath === "/login") {
    return "/";
  }
  if (role !== "MANAGER" && isManagerOnlyPath(fromPath)) {
    return "/";
  }
  return fromPath;
}
