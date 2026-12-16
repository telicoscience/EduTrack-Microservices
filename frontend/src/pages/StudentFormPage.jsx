import { createStudent, getStudentById, updateStudent } from "../api/StudentsApi";
import RecordForm from "../components/RecordForm";

const fields = [
  { name: "name", label: "Student Name", required: true },
  { name: "registration", label: "Registration" },
  { name: "cpf", label: "CPF", inputMode: "numeric" },
  { name: "guardianName", label: "Guardian Name" },
  { name: "grade", label: "Grade" },
  { name: "classGroup", label: "Class Group" },
  { name: "shift", label: "Shift" },
  { name: "status", label: "Status" },
  { name: "averageScore", label: "Average Score", type: "number", step: "any" },
  { name: "attendanceRate", label: "Attendance (%)", type: "number", min: 0, max: 100, step: "any" },
];

export default function StudentFormPage() {
  return (
    <RecordForm title="Student" path="/students" fields={fields}
      getById={getStudentById} create={createStudent} update={updateStudent} />
  );
}
