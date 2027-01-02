import React, { useCallback, useEffect, useState } from "react";
import { ScrollView, StyleSheet, Text, View } from "react-native";
import { BoletimHeader } from "../components/BoletimHeader";
import { Banner, FooterNote, LoadingBlock, Pill, PrimaryButton } from "../components/UiPrimitives";
import { getMyTeachingAssignments } from "../api/boletimApi";
import { useAuth } from "../context/AuthContext";
import { useI18n } from "../i18n/I18nContext";
import { formatDateTime } from "../i18n/formatters";
import { loadClassroomCache, saveClassroomCache } from "../offline/classroomCache";
import { getDefaultOfflineStorage } from "../offline/storageAdapter";
import { COLORS, RADII, SPACING } from "../theme/tokens";

export function TeacherClassesScreen({ onOpenAttendance, onOpenGrades, onOpenPerformance, onSignOut }) {
  const { user } = useAuth();
  const { locale, t } = useI18n();
  const [assignments, setAssignments] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [offlineMode, setOfflineMode] = useState(false);
  const [lastSyncedAt, setLastSyncedAt] = useState(null);

  const loadAssignments = useCallback(async () => {
    setLoading(true);
    setError("");
    const userId = user?.id ?? user?.email;
    try {
      const list = await getMyTeachingAssignments();
      setAssignments(list);
      setOfflineMode(false);
      if (userId) {
        const saved = saveClassroomCache(getDefaultOfflineStorage(), userId, { assignments: list });
        setLastSyncedAt(saved.syncedAt);
      }
    } catch (err) {
      const cached = userId ? loadClassroomCache(getDefaultOfflineStorage(), userId) : null;
      if (cached && !cached.expired && cached.assignments.length > 0) {
        setAssignments(cached.assignments);
        setLastSyncedAt(cached.syncedAt);
        setOfflineMode(true);
        setError("");
      } else {
        setOfflineMode(false);
        setError(err.message || "Could not load your assignments.");
      }
    } finally {
      setLoading(false);
    }
  }, [user]);

  useEffect(() => {
    const task = setTimeout(loadAssignments, 0);
    return () => clearTimeout(task);
  }, [loadAssignments]);

  return (
    <View style={styles.screen}>
      <BoletimHeader role="TEACHER" onSignOut={onSignOut} />
      <ScrollView contentContainerStyle={styles.content}>
        <Text style={styles.title} accessibilityRole="header">
          My Classes
        </Text>
        <Text style={styles.subtitle}>{user?.fullName || user?.email}</Text>

        {offlineMode ? (
          <Banner
            title={t("offline.bannerOffline")}
            message={lastSyncedAt ? t("offline.lastSynced", { time: formatDateTime(lastSyncedAt, locale) }) : ""}
            tone="warning"
          />
        ) : lastSyncedAt ? (
          <Text style={styles.syncMeta}>
            {t("offline.lastSynced", { time: formatDateTime(lastSyncedAt, locale) })}
          </Text>
        ) : null}

        {loading ? <LoadingBlock message="Loading your classes…" /> : null}

        {!loading && error ? (
          <View>
            <Banner title="Class list unavailable" message={error} tone="danger" role="alert" />
            <PrimaryButton label="Try again" onPress={loadAssignments} secondary />
          </View>
        ) : null}

        {!loading && !error ? (
          <>
            {assignments.length === 0 ? (
              <Banner
                title="No active classes"
                message="Ask your school to assign a class, subject and term to your account."
                tone="warning"
              />
            ) : (
              assignments.map((assignment) => (
                <View key={assignment.id} style={styles.card}>
                  <View style={styles.pillRow}>
                    <Pill label={assignment.academicPeriodCode || `Period #${assignment.academicPeriodId}`} />
                    {assignment.schoolCode ? <Pill label={assignment.schoolCode} /> : null}
                    {offlineMode ? <Pill label="Offline" tone="warning" /> : null}
                  </View>

                  <Text style={styles.cardTitle}>
                    Class {assignment.classroomName || `#${assignment.classroomId}`} •{" "}
                    {assignment.subjectName || assignment.subjectCode || `Subject #${assignment.subjectId}`}
                  </Text>
                  <Text style={styles.cardMeta}>
                    {assignment.academicPeriodName || `Period #${assignment.academicPeriodId}`}
                    {assignment.weeklyHours ? ` • ${assignment.weeklyHours}h/week` : ""}
                  </Text>

                  <View style={styles.buttonRow}>
                    {onOpenAttendance ? (
                      <View style={styles.buttonHalf}>
                        <PrimaryButton
                          label="Attendance"
                          onPress={() => onOpenAttendance(assignment)}
                          accessibilityHint="Take daily roll call for this class (works offline)"
                        />
                      </View>
                    ) : null}
                    <View style={styles.buttonHalf}>
                      <PrimaryButton
                        label="Grades"
                        onPress={() => onOpenGrades(assignment)}
                        secondary={Boolean(onOpenAttendance)}
                        accessibilityHint="Enter grades for this class and subject"
                      />
                    </View>
                    <View style={styles.buttonHalf}>
                      <PrimaryButton
                        label="Performance"
                        onPress={() => onOpenPerformance(assignment)}
                        secondary
                        accessibilityHint="View the class average and pending grades"
                      />
                    </View>
                  </View>
                </View>
              ))
            )}

            <PrimaryButton label="Refresh classes" onPress={loadAssignments} secondary />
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
  syncMeta: { fontFamily: "DMSans_400Regular", fontSize: 12, color: COLORS.textMuted, marginBottom: SPACING.md },
  card: {
    backgroundColor: COLORS.cardBg,
    borderRadius: RADII.md,
    borderWidth: 1,
    borderColor: COLORS.cardBorder,
    padding: SPACING.md,
    marginBottom: SPACING.md,
  },
  pillRow: { flexDirection: "row", flexWrap: "wrap", gap: 8, marginBottom: SPACING.sm },
  cardTitle: { fontSize: 17, fontFamily: "DMSans_700Bold", color: COLORS.textPrimary },
  cardMeta: { fontFamily: "DMSans_400Regular", fontSize: 13, color: COLORS.textMuted, marginTop: 3, marginBottom: SPACING.md },
  buttonRow: { flexDirection: "row", flexWrap: "wrap", gap: 10 },
  buttonHalf: { flexGrow: 1, flexBasis: 136 },
});
