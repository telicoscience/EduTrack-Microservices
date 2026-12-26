import { request, classroomUrl } from "./client.js";

export const getRoster = (id, periodId, signal) =>
  request(`${classroomUrl}/classrooms/${id}/enrollments?academicPeriodId=${periodId}&status=ACTIVE`, { signal });

export const enroll = (id, studentId, periodId) =>
  request(`${classroomUrl}/enrollments`, {
    method: "POST",
    data: { classroomId: Number(id), studentId: Number(studentId), academicPeriodId: Number(periodId) },
  });

export const withdraw = id =>
  request(`${classroomUrl}/enrollments/${id}/status`, { method: "PATCH", data: { status: "CANCELLED" } });

export const getPeriods = (year, signal) =>
  request(`${classroomUrl}/academic-periods?schoolYear=${year}`, { signal });

export const getSubjects = async signal =>
  (await request(`${classroomUrl}/subjects`, { signal })).filter(subject => subject.active);

export const getAssignments = (id, signal) =>
  request(`${classroomUrl}/teaching-assignments?classroomId=${id}&status=ACTIVE`, { signal });

export const assign = (classroomId, values) =>
  request(`${classroomUrl}/teaching-assignments`, { method: "POST", data: { classroomId, ...values } });

export const createPeriod = data => request(`${classroomUrl}/academic-periods`, { method: "POST", data });
export const createSubject = data => request(`${classroomUrl}/subjects`, { method: "POST", data });

export const getTeachers = signal => request(`${classroomUrl}/teachers`, { signal });
export const createTeacher = ({ name, employeeCode, email, specialization }) =>
  request(`${classroomUrl}/teachers`, {
    method: "POST",
    data: {
      name: name.trim(),
      employeeCode: employeeCode.trim(),
      email: email.trim(),
      specialization: specialization?.trim() || null,
    },
  });

export async function getActiveTeachers(signal) {
  const teachers = await request(`${classroomUrl}/teachers?activeOnly=true`, { signal });
  return teachers.filter(t => t.active).sort((a, b) =>
    a.name.localeCompare(b.name) || a.employeeCode.localeCompare(b.employeeCode));
}

export const listSubjects = signal => request(`${classroomUrl}/subjects`, { signal });
export const listPeriods = signal => request(`${classroomUrl}/academic-periods`, { signal });
export const getMyTeachingAssignments = signal => request(`${classroomUrl}/teachers/me/assignments`, { signal });
export const getAllActiveAssignments = signal => request(`${classroomUrl}/teaching-assignments?status=ACTIVE`, { signal });
