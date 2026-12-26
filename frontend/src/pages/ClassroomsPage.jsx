import { useAuth } from "../context/useAuth";
import RecordList from "../components/RecordList";
import { getClassrooms, deleteClassroom } from "../api/ClassroomsApi";

const columns = {
  id: "ID", name: "Name", grade: "Grade", schoolYear: "School Year",
  shift: "Shift", capacity: "Capacity",
};

export default function ClassroomsPage() {
  const { user } = useAuth();
  return (
    <RecordList details={user?.role === "MANAGER"} title="Classroom" path="/classrooms" columns={columns}
      load={getClassrooms} remove={deleteClassroom} />
  );
}
