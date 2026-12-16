import { createClassroom, getClassroomById, updateClassroom } from "../api/ClassroomsApi";
import RecordForm from "../components/RecordForm";

const fields = [
  { name: "name", label: "Name", required: true },
  { name: "grade", label: "Grade", required: true },
  { name: "schoolYear", label: "School Year", type: "number", min: 1, required: true },
  { name: "shift", label: "Shift", required: true },
  { name: "capacity", label: "Capacity", type: "number", min: 1, required: true },
];

export default function ClassroomFormPage() {
  return (
    <RecordForm title="Classroom" path="/classrooms" fields={fields}
      getById={getClassroomById} create={createClassroom} update={updateClassroom} />
  );
}
