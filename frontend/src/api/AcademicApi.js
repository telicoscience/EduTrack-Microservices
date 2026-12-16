import { classroomUrl, request } from "./client.js";

const group = id => `${classroomUrl}/classrooms/${id}`;

export const getRoster = (id, signal) => request(`${group(id)}/students`, { signal });
export const enroll = (id, studentId) =>
  request(`${group(id)}/students/${studentId}`, { method: "POST" });
export const withdraw = (id, studentId) =>
  request(`${group(id)}/students/${studentId}`, { method: "DELETE" });
export const getSubjects = signal => request(`${classroomUrl}/subjects`, { signal });
export const createSubject = data => request(`${classroomUrl}/subjects`, { method: "POST", data });
export const getPeriods = (year, signal) =>
  request(`${classroomUrl}/academic-periods?schoolYear=${year}`, { signal });
export const createPeriod = data => request(`${classroomUrl}/academic-periods`, { method: "POST", data });
export const getAssignments = (id, signal) => request(`${group(id)}/assignments`, { signal });
export const assign = (id, data) => request(`${group(id)}/assignments`, { method: "POST", data });
