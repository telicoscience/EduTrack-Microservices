/**
 * Pure helpers for Boletim+ Family Communication screen (Epic #138 / Issue #147):
 * - Separates institutional announcements from absence & published-grade alerts.
 * - Filters out any unpublished/staff-only items defensively.
 * - Sorts upcoming school calendar agenda items with accessible screen-reader labels.
 */

export function partitionFamilyNotifications(items = []) {
  const safe = Array.isArray(items) ? items : [];
  const announcements = [];
  const alerts = [];

  for (const item of safe) {
    if (!item || item.audience === "STAFF_ONLY") {
      continue;
    }
    if (item.eventType === "announcement.published"
        || item.audience === "SCHOOL_ALL"
        || item.audience === "CLASSROOM_SCOPE") {
      announcements.push(item);
    } else if (item.eventType === "attendance.absent" || item.eventType === "grade.published") {
      alerts.push(item);
    }
  }

  return {
    announcements,
    alerts,
    unreadCount: [...announcements, ...alerts].filter((n) => !n.read).length,
  };
}

export function sortCalendarAgenda(events = []) {
  const safe = Array.isArray(events) ? events.filter((e) => e && e.active !== false) : [];
  return [...safe].sort((a, b) => String(a.eventDate || "").localeCompare(String(b.eventDate || "")));
}

export function buildCalendarEventA11yLabel(event) {
  if (!event) return "";
  const datePart = event.eventDate || "";
  const typePart = event.eventType || "EVENT";
  const titlePart = event.title || event.description || typePart;
  return `${datePart} — ${titlePart} (${typePart})`;
}
