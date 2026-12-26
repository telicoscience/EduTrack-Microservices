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
        { to: "/", label: "Dashboard", end: true },
        { to: "/students", label: "Students", end: true },
        { to: "/classrooms", label: "Classrooms" },
        { to: "/teachers", label: "Teachers" },
        { to: "/subjects", label: "Subjects" },
        { to: "/academic-periods", label: "Academic Periods" },
        { to: "/calendar", label: "Calendar" },
        { to: "/gradebook", label: "Gradebook" },
        { to: "/analytics", label: "Analytics" },
        { to: "/students/search", label: "Search" },
        { to: "/api-status", label: "API Status" },
      ];
    case "TEACHER":
      return [
        { to: "/", label: "My Classes", end: true },
        { to: "/workspace", label: "Workspace" },
        { to: "/calendar", label: "Calendar" },
        { to: "/gradebook", label: "Gradebook" },
        { to: "/analytics", label: "Analytics" },
      ];
    case "STUDENT":
      return [
        { to: "/", label: "My Progress", end: true },
        { to: "/gradebook", label: "Gradebook" },
        { to: "/analytics", label: "Analytics" },
      ];
    case "GUARDIAN":
      return [
        { to: "/", label: "My Dependents", end: true },
        { to: "/gradebook", label: "Gradebook" },
        { to: "/analytics", label: "Analytics" },
      ];
    default:
      return [];
  }
}

export function getRouteTitle(pathname, role) {
  if (pathname === "/") {
    if (role === "MANAGER") return "School Operations Dashboard";
    if (role === "TEACHER") return "My Classes";
    if (role === "STUDENT") return "My Progress";
    if (role === "GUARDIAN") return "My Dependents";
    return "Welcome";
  }
  if (pathname === "/login") return "Sign In";
  if (pathname === "/students") return "Students";
  if (pathname === "/students/new") return "Create Student";
  if (pathname === "/students/search") return "Search Students";
  if (/^\/students\/\d+\/edit$/.test(pathname)) return "Edit Student";
  if (/^\/students\/\d+$/.test(pathname)) return "Student Details";
  if (pathname === "/classrooms") return "Classrooms";
  if (pathname === "/classrooms/new") return "Create Classroom";
  if (/^\/classrooms\/\d+\/edit$/.test(pathname)) return "Edit Classroom";
  if (/^\/classrooms\/\d+$/.test(pathname)) return "Classroom Details";
  if (pathname === "/teachers") return "Teachers";
  if (pathname === "/teachers/new") return "Add Teacher";
  if (pathname === "/subjects") return "Subjects";
  if (pathname === "/academic-periods") return "Academic Periods";
  if (pathname === "/workspace" || /^\/workspace\/\d+$/.test(pathname)) return "Teacher Workspace";
  if (pathname === "/calendar") return "School Calendar & Make-Up Classes";
  if (pathname === "/gradebook") return "Gradebook & Report Cards";
  if (pathname === "/analytics") return "Learning Analytics";
  if (pathname === "/api-status") return "API Status";
  return "EduTrack";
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
