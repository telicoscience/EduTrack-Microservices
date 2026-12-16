import RecordList from "../components/RecordList";
import { getStudents, deleteStudent } from "../api/StudentsApi";

const columns = {
  id: "ID", name: "Student Name", registration: "Registration", status: "Status",
};

export default function StudentsPage() {
  return (
    <RecordList title="Student" path="/students" columns={columns}
      load={getStudents} remove={deleteStudent} details />
  );
}
