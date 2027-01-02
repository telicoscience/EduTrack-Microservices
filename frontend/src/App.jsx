import { useEffect } from "react";
import { BrowserRouter, Link, Route, Routes, useLocation } from "react-router-dom";
import "./App.css";
import "./Orbit.css";
import "./School.css";

import { AuthProvider } from "./context/AuthContext";
import { useAuth } from "./context/useAuth";
import { I18nProvider, useI18n } from "./i18n/I18nContext";
import Navbar from "./components/Navbar";
import RequireManager from "./components/RequireManager";
import { getRouteTitle } from "./navigation/roleNavigation";

import Dashboard from "./pages/Dashboard";
import StudentsPage from "./pages/StudentsPage";
import StudentDetailsPage from "./pages/StudentDetailsPage";
import StudentFormPage from "./pages/StudentFormPage";
import SearchStudentsPage from "./pages/SearchStudentsPage";
import ApiStatusPage from "./pages/ApiStatusPage";
import ClassroomsPage from "./pages/ClassroomsPage";
import ClassroomDetailsPage from "./pages/ClassroomDetailsPage";
import ClassroomFormPage from "./pages/ClassroomFormPage";
import AcademicCatalogPage from "./pages/AcademicCatalogPage";
import TeachersPage from "./pages/TeachersPage";
import CreateTeacherPage from "./pages/CreateTeacherPage";
import GradebookPage from "./pages/GradebookPage";
import TeacherWorkspacePage from "./pages/TeacherWorkspacePage";
import CalendarPage from "./pages/CalendarPage";
import AnalyticsPage from "./pages/AnalyticsPage";
import LoginPage from "./pages/LoginPage";

const SHOW_DEMO_BANNER = String(import.meta.env.VITE_DEMO_BANNER ?? "false").toLowerCase() === "true";

function AppShell() {
  const { pathname } = useLocation();
  const { user } = useAuth();
  const { locale, t } = useI18n();
  const reader = ["STUDENT", "GUARDIAN"].includes(user?.role);
  const portal = reader || user?.role === "TEACHER";
  const routeTitle = getRouteTitle(pathname, user?.role, locale === "pt-BR" ? null : t);

  useEffect(() => {
    document.title = `${routeTitle} — ${t("common.brand")}`;
  }, [routeTitle, t]);

  return (
    <div className={portal ? "orbit" : user ? "orbit school manager" : "orbit school guest"}>
      {SHOW_DEMO_BANNER && (
        <div className="orbit-demo-banner no-print" role="note">
          {t("common.demoBanner")}
        </div>
      )}
      <Navbar />
      <div className="sr-only" aria-live="polite" aria-atomic="true">
        {routeTitle}
      </div>

      <main id="main-content" tabIndex={-1}>
        <Routes>
          <Route path="/" element={<Dashboard />} />
          <Route path="/login" element={<LoginPage />} />

          <Route path="/students" element={<StudentsPage />} />
          <Route path="/students/new" element={<RequireManager feature="Create Student"><StudentFormPage /></RequireManager>} />
          <Route path="/students/search" element={<RequireManager feature="Search Students"><SearchStudentsPage /></RequireManager>} />
          <Route path="/students/:id" element={<StudentDetailsPage />} />
          <Route path="/students/:id/edit" element={<RequireManager feature="Edit Student"><StudentFormPage /></RequireManager>} />

          <Route path="/classrooms" element={<ClassroomsPage />} />
          <Route path="/classrooms/new" element={<RequireManager feature="Create Classroom"><ClassroomFormPage /></RequireManager>} />
          <Route path="/classrooms/:id" element={<RequireManager feature="Classroom Details"><ClassroomDetailsPage /></RequireManager>} />
          <Route path="/classrooms/:id/edit" element={<RequireManager feature="Edit Classroom"><ClassroomFormPage /></RequireManager>} />

          <Route path="/subjects" element={<RequireManager feature="Subjects"><AcademicCatalogPage key="subjects" /></RequireManager>} />
          <Route path="/academic-periods" element={<RequireManager feature="Academic Periods"><AcademicCatalogPage key="periods" periods /></RequireManager>} />
          <Route path="/teachers" element={<RequireManager feature="Teachers"><TeachersPage /></RequireManager>} />
          <Route path="/teachers/new" element={<RequireManager feature="Add Teacher"><CreateTeacherPage /></RequireManager>} />

          <Route path="/workspace" element={<TeacherWorkspacePage />} />
          <Route path="/workspace/:assignmentId" element={<TeacherWorkspacePage />} />
          <Route path="/calendar" element={<CalendarPage />} />
          <Route path="/gradebook" element={reader ? <Dashboard /> : <GradebookPage />} />
          <Route path="/analytics" element={<AnalyticsPage />} />
          <Route path="/api-status" element={<ApiStatusPage />} />
        </Routes>
      </main>

      {!portal && <footer className="site-footer">
        <div className="footer-inner">
          <span>{t("common.footerNote")}</span>
          {user && <Link to="/api-status">{t("common.apiStatusLink")}</Link>}
        </div>
      </footer>}
    </div>
  );
}

export default function App() {
  return (
    <I18nProvider>
      <AuthProvider>
        <BrowserRouter>
          <AppShell />
        </BrowserRouter>
      </AuthProvider>
    </I18nProvider>
  );
}
