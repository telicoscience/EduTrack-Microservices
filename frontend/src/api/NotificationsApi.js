import { gatewayUrl, notificationUrl, request } from "./client.js";

export const getNotifications = (signal) => request(`${notificationUrl}/notifications`, { signal });

export const getUnreadNotificationCount = (signal) =>
  request(`${notificationUrl}/notifications/unread-count`, { signal });

export const markNotificationAsRead = (id) =>
  request(`${notificationUrl}/notifications/${id}/read`, { method: "PATCH" });

export const checkGatewayHealth = (signal) =>
  request(`${gatewayUrl}/gateway/health`, { signal, skipAuth: true });
