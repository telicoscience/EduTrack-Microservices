import RecordList from "../components/RecordList";
import { getClassrooms, deleteClassroom } from "../api/ClassroomsApi";

const columns = {
  id: "ID", name: "Name", grade: "Grade", schoolYear: "School Year",
  shift: "Shift", capacity: "Capacity",
};

export default function ClassroomsPage() {
  return (
    <RecordList title="Classroom" path="/classrooms" columns={columns}
      load={getClassrooms} remove={deleteClassroom} details />
  );
}
