import { request, classroomUrl } from "./client.js";

const path = `${classroomUrl}/classrooms`;

export const getClassrooms = (signal) => request(path, { signal });
export const getClassroomById = (id, signal) => request(`${path}/${id}`, { signal });
export const createClassroom = (data) => request(path, { method: "POST", data });
export const updateClassroom = (id, data) => request(`${path}/${id}`, { method: "PUT", data });
export const deleteClassroom = (id) => request(`${path}/${id}`, { method: "DELETE" });
