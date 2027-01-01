import React, { useCallback, useEffect, useState } from "react";
import { KeyboardAvoidingView, Platform, Pressable, ScrollView, StyleSheet, Text, TextInput, View } from "react-native";
import { BoletimHeader } from "../components/BoletimHeader";
import { Banner, FooterNote, LoadingBlock, Pill, PrimaryButton } from "../components/UiPrimitives";
import {
  getAccessibleStudents,
  getActivitiesForContext,
  getClassroomEnrollments,
  getGrades,
  recordGrade,
  updateGrade,
} from "../api/boletimApi";
import { formatScore, parseGradeInput } from "../domain/academicHelpers";
import { COLORS, RADII, SPACING, TOUCH_TARGET } from "../theme/tokens";

export function TeacherGradesScreen({ assignment, onBack, onSignOut }) {
  const [activities, setActivities] = useState([]);
  const [selectedActivity, setSelectedActivity] = useState(null);
  const [students, setStudents] = useState([]);
  const [existingGradesByStudent, setExistingGradesByStudent] = useState(new Map());
  const [inputs, setInputs] = useState({});
  const [fieldErrors, setFieldErrors] = useState({});
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState("");
  const [successMsg, setSuccessMsg] = useState("");
  const [hasUnsaved, setHasUnsaved] = useState(false);

  const loadContext = useCallback(async () => {
    setLoading(true);
    setError("");
    setSuccessMsg("");
    try {
      const [enrollments, allStudents, contextActivities] = await Promise.all([
        getClassroomEnrollments(assignment.classroomId, {
          academicPeriodId: assignment.academicPeriodId,
          status: "ACTIVE",
        }),
        getAccessibleStudents(),
        getActivitiesForContext({
          classroomId: assignment.classroomId,
          subjectId: assignment.subjectId,
          academicPeriodId: assignment.academicPeriodId,
        }),
      ]);
      const studentMap = new Map(allStudents.map((s) => [s.id, s]));
      const roster = enrollments.map((e) => ({
        studentId: e.studentId,
        name: studentMap.get(e.studentId)?.name || `Student #${e.studentId}`,
      }));
      const activeActivities = contextActivities.filter((a) => a.status !== "CANCELLED");

      setStudents(roster);
      setActivities(activeActivities);
      setSelectedActivity((prev) => {
        if (prev && activeActivities.some((a) => a.id === prev.id)) {
          return activeActivities.find((a) => a.id === prev.id);
        }
        return activeActivities[0] || null;
      });
    } catch (err) {
      setError(err.message || "Could not load students and assessments.");
    } finally {
      setLoading(false);
    }
  }, [assignment]);

  useEffect(() => {
    const task = setTimeout(loadContext, 0);
    return () => clearTimeout(task);
  }, [loadContext]);

  const loadGradesForActivity = useCallback(async (activity) => {
    if (!activity) return;
    try {
      const grades = await getGrades({ activityId: activity.id });
      const byStudent = new Map(grades.map((g) => [g.studentId, g]));
      const nextInputs = {};
      for (const g of grades) {
        nextInputs[g.studentId] = g.score === null || g.score === undefined ? "" : formatScore(g.score, 1);
      }
      setExistingGradesByStudent(byStudent);
      setInputs(nextInputs);
      setFieldErrors({});
      setHasUnsaved(false);
    } catch (err) {
      setError(err.message || "Could not load grades for this assessment.");
    }
  }, []);

  useEffect(() => {
    if (!selectedActivity) return;
    const task = setTimeout(() => loadGradesForActivity(selectedActivity), 0);
    return () => clearTimeout(task);
  }, [selectedActivity, loadGradesForActivity]);

  function handleChangeScore(studentId, text) {
    setInputs((prev) => ({ ...prev, [studentId]: text }));
    setHasUnsaved(true);
    setSuccessMsg("");
    const parsed = parseGradeInput(text, selectedActivity?.maxScore ?? 10);
    setFieldErrors((prev) => ({ ...prev, [studentId]: parsed.valid ? null : parsed.error }));
  }

  async function handleSaveAll(publish = false) {
    if (!selectedActivity) return;
    const maxScore = selectedActivity.maxScore ?? 10;
    const validationErrors = {};
    const pendingSaves = [];

    for (const student of students) {
      const raw = inputs[student.studentId] ?? "";
      const parsed = parseGradeInput(raw, maxScore);
      if (!parsed.valid) {
        validationErrors[student.studentId] = parsed.error;
        continue;
      }
      const existing = existingGradesByStudent.get(student.studentId);
      const targetStatus = publish ? "PUBLISHED" : existing?.status || "DRAFT";
      if (!existing && parsed.score === null) {
        continue; // Keep untouched pending student uncreated unless explicitly scored or already exists
      }
      const scoreChanged = existing ? existing.score !== parsed.score : true;
      const statusChanged = existing ? existing.status !== targetStatus : true;
      if (scoreChanged || statusChanged) {
        pendingSaves.push({ student, existing, score: parsed.score, status: targetStatus });
      }
    }

    if (Object.keys(validationErrors).length > 0) {
      setFieldErrors(validationErrors);
      setError("Check the highlighted fields before saving.");
      return;
    }
    if (pendingSaves.length === 0) {
      setSuccessMsg("No changes to save.");
      setHasUnsaved(false);
      return;
    }

    setSaving(true);
    setError("");
    setSuccessMsg("");
    try {
      for (const item of pendingSaves) {
        if (item.existing) {
          await updateGrade(item.existing.id, {
            score: item.score,
            status: item.status,
            reason: publish ? "Published via Boletim+ Mobile" : "Updated via Boletim+ Mobile",
            expectedVersion: item.existing.version,
          });
        } else {
          await recordGrade({
            studentId: item.student.studentId,
            activityId: selectedActivity.id,
            score: item.score,
            status: item.status,
            reason: "Recorded via Boletim+ Mobile",
          });
        }
      }
      await loadGradesForActivity(selectedActivity);
      setSuccessMsg(`${pendingSaves.length} records saved.`);
      setHasUnsaved(false);
    } catch (err) {
      setError(
        `${err.message} Your entries are still here. Try again.`
      );
    } finally {
      setSaving(false);
    }
  }

  const gradedCount = students.filter((s) => {
    const g = existingGradesByStudent.get(s.studentId);
    return g && g.score !== null && g.score !== undefined;
  }).length;

  return (
    <View style={styles.screen}>
      <BoletimHeader role="TEACHER" onBack={onBack} onSignOut={onSignOut} />
      <KeyboardAvoidingView
        style={styles.keyboardAvoid}
        behavior={Platform.OS === "ios" ? "padding" : "height"}
      >
        <ScrollView contentContainerStyle={styles.content} keyboardShouldPersistTaps="handled">
        <Text style={styles.title} accessibilityRole="header">
          Grades
        </Text>
        <Text style={styles.subtitle}>
          Class {assignment.classroomName || `#${assignment.classroomId}`} •{" "}
          {assignment.subjectName || assignment.subjectCode} •{" "}
          {assignment.academicPeriodName || assignment.academicPeriodCode}
        </Text>

        <View style={styles.pillRow}>
          <Pill label={`${gradedCount}/${students.length} grades`} />
          <Pill label={hasUnsaved ? "Unsaved changes" : "Synced"} tone={hasUnsaved ? "warning" : "success"} />
        </View>

        {loading ? <LoadingBlock message="Loading gradebook…" /> : null}

        {!loading && error ? (
          <Banner title="Gradebook error" message={error} tone="danger" role="alert" />
        ) : null}

        {!loading && successMsg ? <Banner title="Saved" message={successMsg} tone="success" /> : null}

        {!loading && activities.length === 0 ? (
          <Banner
            title="No assessments yet"
            message="Create an activity in EduTrack Web before entering grades."
            tone="warning"
          />
        ) : null}

        {!loading && activities.length > 0 ? (
          <>
            <View style={styles.card}>
              <Text style={styles.sectionHeading}>Selected assessment</Text>
              <View style={styles.activityList}>
                {activities.map((act) => {
                  const selected = selectedActivity?.id === act.id;
                  return (
                    <Pressable
                      key={act.id}
                      onPress={() => setSelectedActivity(act)}
                      style={[styles.activityChip, selected && styles.activityChipSelected]}
                      accessibilityRole="button"
                      accessibilityState={{ selected }}
                    >
                      <Text style={[styles.activityChipText, selected && styles.activityChipTextSelected]}>
                        {act.title} (max. {formatScore(act.maxScore, 1)})
                      </Text>
                    </Pressable>
                  );
                })}
              </View>
            </View>

            <View style={styles.card}>
              <View style={styles.tableHeader}>
                <Text style={styles.tableHeaderText}>Student</Text>
                <Text style={[styles.tableHeaderText, { color: COLORS.primary }]}>Grade</Text>
              </View>

              {students.length === 0 ? (
                <Text style={styles.emptyText}>No students enrolled for this term.</Text>
              ) : (
                students.map((stu, idx) => {
                  const errMsg = fieldErrors[stu.studentId];
                  const existing = existingGradesByStudent.get(stu.studentId);
                  return (
                    <View key={stu.studentId} style={[styles.studentRow, idx > 0 && styles.rowBorder]}>
                      <View style={styles.studentInfo}>
                        <Text style={styles.studentName}>{stu.name}</Text>
                        <Text style={styles.studentStatus}>
                          {existing ? `${existing.status}` : "Pending (—)"}
                        </Text>
                        {errMsg ? <Text style={styles.fieldError}>{errMsg}</Text> : null}
                      </View>
                      <TextInput
                        value={inputs[stu.studentId] ?? ""}
                        onChangeText={(txt) => handleChangeScore(stu.studentId, txt)}
                        placeholder="—"
                        placeholderTextColor={COLORS.textMuted}
                        keyboardType="decimal-pad"
                        style={[styles.scoreInput, errMsg && styles.scoreInputError]}
                        accessibilityLabel={`Grade for ${stu.name}`}
                        accessibilityHint={`Enter a score between 0 and ${selectedActivity?.maxScore ?? 10}, or leave blank for pending`}
                      />
                    </View>
                  );
                })
              )}
            </View>

            <Banner
              title={`Grades from 0 to ${formatScore(selectedActivity?.maxScore ?? 10, 1)}`}
              message="Blank fields stay pending (—). Enter 0 to record a zero."
              tone="info"
            />

            <View style={styles.actionStack}>
              <PrimaryButton
                label={saving ? "Saving…" : "Save grades"}
                onPress={() => handleSaveAll(false)}
                disabled={saving || students.length === 0}
              />
              <PrimaryButton
                label={saving ? "Publishing…" : "Save and publish"}
                onPress={() => handleSaveAll(true)}
                disabled={saving || students.length === 0}
                secondary
              />
            </View>
          </>
        ) : null}

        <FooterNote />
        </ScrollView>
      </KeyboardAvoidingView>
    </View>
  );
}

const styles = StyleSheet.create({
  screen: { flex: 1, backgroundColor: COLORS.canvasBg },
  keyboardAvoid: { flex: 1 },
  content: { padding: SPACING.md, maxWidth: 560, width: "100%", alignSelf: "center" },
  title: { fontSize: 26, fontFamily: "SpaceGrotesk_700Bold", color: COLORS.textPrimary },
  subtitle: { fontFamily: "DMSans_400Regular", fontSize: 14, color: COLORS.textMuted, marginTop: 4, marginBottom: SPACING.sm + 4 },
  pillRow: { flexDirection: "row", flexWrap: "wrap", gap: 8, marginBottom: SPACING.md },
  card: {
    backgroundColor: COLORS.cardBg,
    borderRadius: RADII.md,
    borderWidth: 1,
    borderColor: COLORS.cardBorder,
    padding: SPACING.md,
    marginBottom: SPACING.md,
  },
  sectionHeading: { fontSize: 14, fontFamily: "DMSans_700Bold", color: COLORS.textMuted, marginBottom: 8 },
  activityList: { flexDirection: "row", flexWrap: "wrap", gap: 8 },
  activityChip: {
    minHeight: TOUCH_TARGET.minHeight,
    justifyContent: "center",
    paddingHorizontal: 12,
    borderRadius: RADII.sm,
    backgroundColor: COLORS.canvasBg,
    borderWidth: 1,
    borderColor: COLORS.cardBorder,
  },
  activityChipSelected: {
    backgroundColor: COLORS.primarySoftBg,
    borderColor: COLORS.primary,
  },
  activityChipText: { fontSize: 13, fontFamily: "DMSans_700Bold", color: COLORS.textPrimary },
  activityChipTextSelected: { color: COLORS.primarySoftText, fontFamily: "DMSans_700Bold" },
  tableHeader: {
    flexDirection: "row",
    justifyContent: "space-between",
    paddingBottom: 10,
    borderBottomWidth: 1,
    borderBottomColor: COLORS.divider,
  },
  tableHeaderText: { fontSize: 13, fontFamily: "DMSans_700Bold", color: COLORS.textMuted },
  studentRow: {
    flexDirection: "row",
    alignItems: "center",
    justifyContent: "space-between",
    paddingVertical: 10,
  },
  rowBorder: { borderTopWidth: 1, borderTopColor: COLORS.divider },
  studentInfo: { flex: 1, paddingRight: 12 },
  studentName: { fontSize: 15, fontFamily: "DMSans_700Bold", color: COLORS.textPrimary },
  studentStatus: { fontFamily: "DMSans_400Regular", fontSize: 12, color: COLORS.textMuted, marginTop: 2 },
  fieldError: { fontSize: 12, color: COLORS.dangerText, marginTop: 3, fontFamily: "DMSans_700Bold" },
  scoreInput: {
    width: 82,
    minHeight: TOUCH_TARGET.minHeight,
    borderWidth: 1.5,
    borderColor: COLORS.inputBorder,
    borderRadius: RADII.sm,
    textAlign: "center",
    fontSize: 16,
    fontFamily: "DMSans_700Bold",
    color: COLORS.primary,
    backgroundColor: COLORS.inputBg,
  },
  scoreInputError: { borderColor: COLORS.dangerText },
  emptyText: { fontFamily: "DMSans_400Regular", fontSize: 14, color: COLORS.textMuted, paddingTop: 12 },
  actionStack: { gap: 10 },
});
