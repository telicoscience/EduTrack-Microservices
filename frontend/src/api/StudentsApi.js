import { request, studentUrl } from "./client.js";

const path = `${studentUrl}/students`;

export const getStudents = (signal) => request(path, { signal });
export const getStudentDirectory = (signal) => request(`${path}/directory`, { signal });
export const getStudentById = (id, signal) => request(`${path}/${id}`, { signal });
export const searchStudentsByName = (name) =>
  request(`${path}/search?name=${encodeURIComponent(name)}`);
export const createStudent = (data) => request(path, { method: "POST", data });
export const updateStudent = (id, data) => request(`${path}/${id}`, { method: "PUT", data });
export const deleteStudent = (id) => request(`${path}/${id}`, { method: "DELETE" });
