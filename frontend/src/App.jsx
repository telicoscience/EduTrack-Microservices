import { BrowserRouter, Routes, Route } from "react-router-dom";
import "./App.css";

import Navbar from "./components/Navbar";

import Dashboard from "./pages/Dashboard";
import StudentsPage from "./pages/StudentsPage";
import StudentDetailsPage from "./pages/StudentDetailsPage";
import StudentFormPage from "./pages/StudentFormPage";
import SearchStudentsPage from "./pages/SearchStudentsPage";
import ApiStatusPage from "./pages/ApiStatusPage";
import ClassroomsPage from "./pages/ClassroomsPage";
import ClassroomDetailsPage from "./pages/ClassroomDetailsPage";
import ClassroomFormPage from "./pages/ClassroomFormPage";

export default function App() {
  return (
    <BrowserRouter>
      <Navbar />

      <main>
        <Routes>
          <Route path="/" element={<Dashboard />} />

          <Route path="/students" element={<StudentsPage />} />
          <Route path="/students/new" element={<StudentFormPage />} />
          <Route path="/students/search" element={<SearchStudentsPage />} />
          <Route path="/students/:id" element={<StudentDetailsPage />} />
          <Route path="/students/:id/edit" element={<StudentFormPage />} />

          <Route path="/classrooms" element={<ClassroomsPage />} />
          <Route path="/classrooms/new" element={<ClassroomFormPage />} />
          <Route path="/classrooms/:id" element={<ClassroomDetailsPage />} />
          <Route path="/classrooms/:id/edit" element={<ClassroomFormPage />} />

          <Route path="/api-status" element={<ApiStatusPage />} />
        </Routes>
      </main>
    </BrowserRouter>
  );
}