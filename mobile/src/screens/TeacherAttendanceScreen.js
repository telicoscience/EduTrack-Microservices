import React, { useCallback, useEffect, useState } from "react";
import { Pressable, ScrollView, StyleSheet, Text, View } from "react-native";
import { BoletimHeader } from "../components/BoletimHeader";
import { Banner, FooterNote, LoadingBlock, Pill, PrimaryButton } from "../components/UiPrimitives";
import {
  getAccessibleStudents,
  getClassroomEnrollments,
  getDailyAttendance,
  saveDailyAttendance,
} from "../api/boletimApi";
import { useAuth } from "../context/AuthContext";
import { loadClassroomCache, saveClassroomCache } from "../offline/classroomCache";
import {
  createInitialRollCall,
  enqueueAttendanceMutation,
  loadAttendanceQueue,
  removeAttendanceQueueItem,
} from "../offline/attendanceQueue";
import { getDefaultOfflineStorage } from "../offline/storageAdapter";
import { COLORS, RADII, SPACING, TOUCH_TARGET } from "../theme/tokens";

const STATUS_BUTTONS = [
  { code: "PRESENT", label: "Present" },
  { code: "ABSENT", label: "Absent" },
  { code: "JUSTIFIED", label: "Justified" },
];

function todayIso() {
  const now = new Date();
  const y = now.getFullYear();
  const m = String(now.getMonth() + 1).padStart(2, "0");
  const d = String(now.getDate()).padStart(2, "0");
  return `${y}-${m}-${d}`;
}

export function TeacherAttendanceScreen({ assignment, onBack, onSignOut }) {
  const { user } = useAuth();
  const userId = user?.id ?? user?.email;
  const [attendanceDate] = useState(() => todayIso());
  const [roster, setRoster] = useState([]);
  const [rollCall, setRollCall] = useState({});
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [offlineMode, setOfflineMode] = useState(false);
  const [pendingCount, setPendingCount] = useState(0);
  const [statusMessage, setStatusMessage] = useState("");
  const [error, setError] = useState("");

  const refreshPending = useCallback(() => {
    if (!userId) return;
    const queue = loadAttendanceQueue(getDefaultOfflineStorage(), userId);
    setPendingCount(queue.filter((item) => item.assignmentId === Number(assignment.id)).length);
  }, [userId, assignment.id]);

  const loadRoster = useCallback(async () => {
    setLoading(true);
    setError("");
    const storage = getDefaultOfflineStorage();
    try {
      const [enrollments, allStudents] = await Promise.all([
        getClassroomEnrollments(assignment.classroomId, {
          academicPeriodId: assignment.academicPeriodId,
          status: "ACTIVE",
        }),
        getAccessibleStudents(),
      ]);
      const studentMap = new Map(allStudents.map((s) => [s.id, s]));
      const nextRoster = enrollments.map((e) => ({
        studentId: e.studentId,
        name: studentMap.get(e.studentId)?.name || `Student #${e.studentId}`,
        registration: studentMap.get(e.studentId)?.registration || null,
      }));
      setRoster(nextRoster);
      setOfflineMode(false);
      if (userId) {
        saveClassroomCache(storage, userId, {
          rostersByAssignment: { [assignment.id]: nextRoster },
        });
      }
      const initial = createInitialRollCall(nextRoster);
      try {
        const existing = await getDailyAttendance(assignment.id, attendanceDate);
        if (existing?.entries) {
          for (const entry of existing.entries) {
            if (initial[String(entry.studentId)]) {
              initial[String(entry.studentId)].status = entry.status || "UNRECORDED";
            }
          }
        }
      } catch {
        // New day roll call starts strictly UNRECORDED
      }
      setRollCall(initial);
    } catch {
      const cached = userId ? loadClassroomCache(storage, userId) : null;
      const cachedRoster = cached && !cached.expired ? cached.rostersByAssignment?.[String(assignment.id)] : null;
      if (cachedRoster && cachedRoster.length > 0) {
        setRoster(cachedRoster);
        setRollCall(createInitialRollCall(cachedRoster));
        setOfflineMode(true);
      } else {
        setError("Could not load roster. Connect once to cache this class for offline roll call.");
      }
    } finally {
      refreshPending();
      setLoading(false);
    }
  }, [assignment, attendanceDate, userId, refreshPending]);

  useEffect(() => {
    const task = setTimeout(loadRoster, 0);
    return () => clearTimeout(task);
  }, [loadRoster]);

  function markStatus(studentId, status) {
    setRollCall((prev) => ({
      ...prev,
      [String(studentId)]: {
        ...(prev[String(studentId)] || { studentId }),
        status,
      },
    }));
    setStatusMessage("");
    setError("");
  }

  async function handleSave() {
    if (!userId) return;
    setSaving(true);
    setError("");
    setStatusMessage("");
    const storage = getDefaultOfflineStorage();
    const entries = Object.values(rollCall);
    try {
      const queued = enqueueAttendanceMutation(storage, userId, {
        assignmentId: assignment.id,
        attendanceDate,
        teachingPeriods: 1,
        entries,
      });
      refreshPending();

      try {
        await saveDailyAttendance(
          assignment.id,
          {
            attendanceDate: queued.attendanceDate,
            teachingPeriods: queued.teachingPeriods,
            entries: queued.entries,
          },
          { idempotencyKey: queued.idempotencyKey }
        );
        removeAttendanceQueueItem(storage, userId, queued.id);
        setOfflineMode(false);
        setStatusMessage("Daily attendance synchronized with server.");
      } catch (apiErr) {
        if (apiErr.status === 0 || apiErr.code === "NETWORK_ERROR") {
          setOfflineMode(true);
          setStatusMessage("Saved offline in local sync queue. Will synchronize automatically when reconnected.");
        } else {
          setError(apiErr.message || "Could not synchronize attendance.");
        }
      }
      refreshPending();
    } catch (validationErr) {
      setError(validationErr.message);
    } finally {
      setSaving(false);
    }
  }

  return (
    <View style={styles.screen}>
      <BoletimHeader role="TEACHER" onBack={onBack} onSignOut={onSignOut} />
      <ScrollView contentContainerStyle={styles.content}>
        <Text style={styles.title} accessibilityRole="header">
          Daily Attendance
        </Text>
        <Text style={styles.subtitle}>
          Class {assignment.classroomName || `#${assignment.classroomId}`} • {attendanceDate}
        </Text>

        <View style={styles.pillRow}>
          {offlineMode ? <Pill label="Offline mode" tone="warning" /> : <Pill label="Online" tone="success" />}
          {pendingCount > 0 ? <Pill label={`${pendingCount} unsynced`} tone="warning" /> : null}
        </View>

        {loading ? <LoadingBlock message="Loading class roster…" /> : null}
        {error ? <Banner title="Attendance notice" message={error} tone="danger" role="alert" /> : null}
        {statusMessage ? <Banner title="Saved" message={statusMessage} tone="success" /> : null}

        {!loading && roster.length > 0 ? (
          <>
            {roster.map((student) => {
              const current = rollCall[String(student.studentId)]?.status || "UNRECORDED";
              return (
                <View key={student.studentId} style={styles.card}>
                  <Text style={styles.studentName}>{student.name}</Text>
                  <Text style={styles.studentMeta}>
                    {student.registration ? `Reg. ${student.registration} • ` : ""}Status: {current}
                  </Text>
                  <View style={styles.statusRow}>
                    {STATUS_BUTTONS.map((btn) => {
                      const active = current === btn.code;
                      return (
                        <Pressable
                          key={btn.code}
                          onPress={() => markStatus(student.studentId, btn.code)}
                          style={[styles.statusBtn, active && styles.statusBtnActive]}
                          accessibilityRole="button"
                          accessibilityState={{ selected: active }}
                        >
                          <Text style={[styles.statusBtnText, active && styles.statusBtnTextActive]}>
                            {btn.label}
                          </Text>
                        </Pressable>
                      );
                    })}
                  </View>
                </View>
              );
            })}

            <PrimaryButton
              label={saving ? "Saving…" : "Save daily attendance"}
              onPress={handleSave}
              disabled={saving}
            />
          </>
        ) : null}

        <FooterNote />
      </ScrollView>
    </View>
  );
}

const styles = StyleSheet.create({
  screen: { flex: 1, backgroundColor: COLORS.canvasBg },
  content: { padding: SPACING.md, maxWidth: 560, width: "100%", alignSelf: "center" },
  title: { fontSize: 26, fontFamily: "SpaceGrotesk_700Bold", color: COLORS.textPrimary },
  subtitle: { fontFamily: "DMSans_400Regular", fontSize: 14, color: COLORS.textMuted, marginTop: 4, marginBottom: SPACING.sm },
  pillRow: { flexDirection: "row", flexWrap: "wrap", gap: 8, marginBottom: SPACING.md },
  card: {
    backgroundColor: COLORS.cardBg,
    borderRadius: RADII.md,
    borderWidth: 1,
    borderColor: COLORS.cardBorder,
    padding: SPACING.md,
    marginBottom: SPACING.sm,
  },
  studentName: { fontFamily: "DMSans_700Bold", fontSize: 15, color: COLORS.textPrimary },
  studentMeta: { fontFamily: "DMSans_400Regular", fontSize: 12, color: COLORS.textMuted, marginTop: 2, marginBottom: SPACING.sm },
  statusRow: { flexDirection: "row", gap: 8, flexWrap: "wrap" },
  statusBtn: {
    minHeight: TOUCH_TARGET.minHeight,
    minWidth: 84,
    justifyContent: "center",
    alignItems: "center",
    paddingHorizontal: 12,
    borderRadius: RADII.sm,
    borderWidth: 1,
    borderColor: COLORS.cardBorder,
    backgroundColor: COLORS.canvasBg,
  },
  statusBtnActive: {
    backgroundColor: COLORS.primary,
    borderColor: COLORS.primary,
  },
  statusBtnText: { fontFamily: "DMSans_700Bold", fontSize: 13, color: COLORS.textPrimary },
  statusBtnTextActive: { color: "#FFFFFF" },
});
