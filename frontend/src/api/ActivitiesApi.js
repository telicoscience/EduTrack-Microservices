import { request, activityUrl } from "./client.js";

const path = `${activityUrl}/activities`;

function buildQuery(params = {}) {
  const query = new URLSearchParams();
  Object.entries(params).forEach(([key, value]) => {
    if (value !== undefined && value !== null && value !== "") {
      query.set(key, String(value));
    }
  });
  const encoded = query.toString();
  return encoded ? `?${encoded}` : "";
}

export const getActivities = (signal) => request(path, { signal });
export const getActivitiesFiltered = (filters = {}, signal) =>
  request(`${path}${buildQuery(filters)}`, { signal });
export const getActivityById = (id, signal) => request(`${path}/${id}`, { signal });
export const createActivity = (data) => request(path, { method: "POST", data });
