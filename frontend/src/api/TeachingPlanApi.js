import { classroomUrl, request } from "./client.js";

function buildQuery(params = {}) {
  const query = new URLSearchParams();
  Object.entries(params).forEach(([k, v]) => {
    if (v !== undefined && v !== null && v !== "" && v !== false) {
      query.set(k, String(v));
    }
  });
  const qs = query.toString();
  return qs ? `?${qs}` : "";
}

export function searchBnccSkills(filters = {}, signal) {
  return request(`${classroomUrl}/bncc-skills${buildQuery(filters)}`, { signal });
}

export function listTeachingPlans(filters = {}, signal) {
  return request(`${classroomUrl}/teaching-plans${buildQuery(filters)}`, { signal });
}

export function createTeachingPlan(payload) {
  return request(`${classroomUrl}/teaching-plans`, {
    method: "POST",
    data: payload,
  });
}

export function updateTeachingPlan(id, payload) {
  return request(`${classroomUrl}/teaching-plans/${id}`, {
    method: "PUT",
    data: payload,
  });
}

export function archiveTeachingPlan(id) {
  return request(`${classroomUrl}/teaching-plans/${id}`, {
    method: "DELETE",
  });
}

export function previewApplyTeachingPlan(planId, payload) {
  return request(`${classroomUrl}/teaching-plans/${planId}/apply/preview`, {
    method: "POST",
    data: payload,
  });
}

export function applyTeachingPlan(planId, payload) {
  return request(`${classroomUrl}/teaching-plans/${planId}/apply`, {
    method: "POST",
    data: payload,
  });
}
