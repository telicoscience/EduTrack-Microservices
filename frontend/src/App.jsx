import { BrowserRouter, Routes, Route } from "react-router-dom";
import "./App.css";

import { AuthProvider } from "./context/AuthContext";
import Navbar from "./components/Navbar";
import RequireManager from "./components/RequireManager";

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
import AnalyticsPage from "./pages/AnalyticsPage";
import LoginPage from "./pages/LoginPage";

export default function App() {
  return (
    <AuthProvider>
      <BrowserRouter>
        <Navbar />

        <main>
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

            <Route path="/gradebook" element={<GradebookPage />} />
            <Route path="/analytics" element={<AnalyticsPage />} />
            <Route path="/api-status" element={<ApiStatusPage />} />
          </Routes>
        </main>
      </BrowserRouter>
    </AuthProvider>
  );
}
