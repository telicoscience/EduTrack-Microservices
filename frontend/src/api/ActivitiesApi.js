import { request, activityUrl } from "./client.js";

const path = `${activityUrl}/activities`;

export const getActivities = (signal) => request(path, { signal });
export const getActivityById = (id, signal) => request(`${path}/${id}`, { signal });
export const createActivity = (data) => request(path, { method: "POST", data });
