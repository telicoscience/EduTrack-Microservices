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

export function getNavigationItems(role) {
  switch (role) {
    case "MANAGER":
      return [
        { to: "/", label: "Painel", end: true },
        { to: "/students", label: "Estudantes", end: true },
        { to: "/classrooms", label: "Turmas" },
        { to: "/teachers", label: "Docentes" },
        { to: "/subjects", label: "Disciplinas" },
        { to: "/academic-periods", label: "Períodos Letivos" },
        { to: "/calendar", label: "Calendário" },
        { to: "/gradebook", label: "Boletim" },
        { to: "/analytics", label: "Indicadores" },
        { to: "/students/search", label: "Buscar" },
        { to: "/api-status", label: "Status das APIs" },
      ];
    case "TEACHER":
      return [
        { to: "/", label: "Minhas Turmas", end: true },
        { to: "/analytics", label: "Indicadores" },
        { to: "/calendar", label: "Calendário" },
        { to: "/gradebook", label: "Boletim" },
      ];
    case "STUDENT":
    case "GUARDIAN":
      return [
        { to: "/", label: role === "STUDENT" ? "Minhas Notas" : "Meus Dependentes", end: true },
        { to: "/analytics", label: "Indicadores" },
      ];
    default:
      return [];
  }
}

export function getRouteTitle(pathname, role) {
  if (pathname === "/" || (pathname === "/gradebook" && ["STUDENT", "GUARDIAN"].includes(role))) {
    if (role === "MANAGER") return "Painel de Supervisão e Gestão";
    if (role === "TEACHER") return "Minhas Turmas";
    if (role === "STUDENT") return "Minhas Notas";
    if (role === "GUARDIAN") return "Meus Dependentes";
    return "Boas-vindas";
  }
  if (pathname === "/login") return "Entrar";
  if (pathname === "/students") return "Estudantes";
  if (pathname === "/students/new") return "Cadastrar Estudante";
  if (pathname === "/students/search") return "Buscar Estudantes";
  if (/^\/students\/\d+\/edit$/.test(pathname)) return "Editar Estudante";
  if (/^\/students\/\d+$/.test(pathname)) return "Detalhes do Estudante";
  if (pathname === "/classrooms") return "Turmas";
  if (pathname === "/classrooms/new") return "Cadastrar Turma";
  if (/^\/classrooms\/\d+\/edit$/.test(pathname)) return "Editar Turma";
  if (/^\/classrooms\/\d+$/.test(pathname)) return "Detalhes da Turma";
  if (pathname === "/teachers") return "Docentes";
  if (pathname === "/teachers/new") return "Cadastrar Docente";
  if (pathname === "/subjects") return "Disciplinas";
  if (pathname === "/academic-periods") return "Períodos Letivos";
  if (pathname === "/workspace" || /^\/workspace\/\d+$/.test(pathname)) return "Diário do Professor";
  if (pathname === "/calendar") return "Calendário Escolar e Reposições";
  if (pathname === "/gradebook") return "Boletim e Notas";
  if (pathname === "/analytics") return "Indicadores de Aprendizagem";
  if (pathname === "/api-status") return "Status das APIs";
  return "Boletim+";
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
