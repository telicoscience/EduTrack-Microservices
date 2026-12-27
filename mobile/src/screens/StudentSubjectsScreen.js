import React, { useCallback, useEffect, useState } from "react";
import { Pressable, ScrollView, StyleSheet, Text, View } from "react-native";
import { BoletimHeader } from "../components/BoletimHeader";
import { Banner, FooterNote, LoadingBlock, PrimaryButton } from "../components/UiPrimitives";
import {
  getAcademicPeriods,
  getMyStudentProfile,
  getStudentReportCard,
  getSubjects,
} from "../api/boletimApi";
import {
  buildPeriodNameMap,
  buildSubjectNameMap,
  formatScore,
  translateAcademicResult,
  translatePublicationStatus,
} from "../domain/academicHelpers";
import { COLORS, RADII, SPACING, TOUCH_TARGET } from "../theme/tokens";

export function StudentSubjectsScreen({ onOpenSubject, onSignOut }) {
  const [student, setStudent] = useState(null);
  const [reportCard, setReportCard] = useState(null);
  const [subjectNames, setSubjectNames] = useState(new Map());
  const [periodNames, setPeriodNames] = useState(new Map());
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");

  const loadData = useCallback(async () => {
    setLoading(true);
    setError("");
    try {
      const [me, subjects, periods] = await Promise.all([
        getMyStudentProfile(),
        getSubjects().catch(() => []),
        getAcademicPeriods().catch(() => []),
      ]);
      const card = await getStudentReportCard(me.id, { publishedOnly: true });
      setStudent(me);
      setSubjectNames(buildSubjectNameMap(subjects));
      setPeriodNames(buildPeriodNameMap(periods));
      setReportCard(card);
    } catch (err) {
      setError(err.message || "Could not load your subjects.");
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    const task = setTimeout(loadData, 0);
    return () => clearTimeout(task);
  }, [loadData]);

  return (
    <View style={styles.screen}>
      <BoletimHeader role="STUDENT" onSignOut={onSignOut} />
      <ScrollView contentContainerStyle={styles.content}>
        <Text style={styles.title} accessibilityRole="header">
          My Grades
        </Text>
        {student ? (
          <Text style={styles.subtitle}>
            {student.name}
            {student.grade ? ` • ${student.grade}` : ""}
            {student.registration ? ` • Registration ${student.registration}` : ""}
          </Text>
        ) : null}

        <Banner
          title="Published results"
          message="Averages are provisional until all assessments are finalized."
          tone="info"
        />

        {loading ? <LoadingBlock message="Loading grades…" /> : null}

        {!loading && error ? (
          <View>
            <Banner title="Could not load your report" message={error} tone="danger" role="alert" />
            <PrimaryButton label="Try again" onPress={loadData} secondary />
          </View>
        ) : null}

        {!loading && !error && reportCard ? (
          <>
            {reportCard.subjects?.length === 0 ? (
              <Banner
                title="No grades yet"
                message="Subjects and averages will appear when grades are published."
                tone="info"
              />
            ) : (
              reportCard.subjects.map((entry) => {
                const subjectName = subjectNames.get(entry.subjectId) || `Subject #${entry.subjectId}`;
                const periodLabel = periodNames.get(entry.academicPeriodId) || `Period #${entry.academicPeriodId}`;
                const pub = translatePublicationStatus(entry.publicationStatus);
                const res = translateAcademicResult(entry.academicResult);

                return (
                  <Pressable
                    key={`${entry.academicPeriodId}-${entry.subjectId}`}
                    onPress={() =>
                      onOpenSubject({
                        studentName: student?.name || reportCard.studentName,
                        periodLabel,
                        subjectName,
                        entry,
                      })
                    }
                    style={({ pressed }) => [styles.subjectCard, pressed && styles.pressed]}
                    accessibilityRole="button"
                    accessibilityLabel={`${subjectName}, average ${formatScore(entry.finalAverage, 1)}, ${res.label}, tap for details`}
                  >
                    <View style={styles.cardHeader}>
                      <Text style={styles.subjectName}>{subjectName}</Text>
                      <Text style={styles.detailsLink}>Details</Text>
                    </View>
                    <Text style={styles.cardMeta}>
                      {pub.shortLabel} average: {formatScore(entry.finalAverage, 1)} • {res.label}
                    </Text>
                    <Text style={styles.cardSubMeta}>
                      {periodLabel} • {entry.gradedCount} graded
                      {entry.missingCount > 0 ? ` • ${entry.missingCount} pending` : ""}
                    </Text>
                  </Pressable>
                );
              })
            )}

            <View style={{ marginTop: SPACING.sm }}>
              <PrimaryButton label="Refresh grades" onPress={loadData} secondary />
            </View>
          </>
        ) : null}

        <FooterNote />
      </ScrollView>
    </View>
  );
}

const styles = StyleSheet.create({
  screen: { flex: 1, backgroundColor: COLORS.canvasBg },
  content: { padding: SPACING.md, maxWidth: 540, width: "100%", alignSelf: "center" },
  title: { fontSize: 26, fontFamily: "SpaceGrotesk_700Bold", color: COLORS.textPrimary },
  subtitle: { fontFamily: "DMSans_400Regular", fontSize: 14, color: COLORS.textMuted, marginTop: 4, marginBottom: SPACING.md },
  subjectCard: {
    backgroundColor: COLORS.cardBg,
    borderRadius: RADII.md,
    borderWidth: 1,
    borderColor: COLORS.cardBorder,
    padding: SPACING.md,
    marginBottom: SPACING.sm + 2,
    minHeight: TOUCH_TARGET.minHeight + 36,
    justifyContent: "center",
  },
  pressed: { opacity: 0.78 },
  cardHeader: {
    flexDirection: "row",
    alignItems: "center",
    justifyContent: "space-between",
    marginBottom: 4,
  },
  subjectName: { fontSize: 17, fontFamily: "DMSans_700Bold", color: COLORS.textPrimary, flex: 1 },
  detailsLink: { fontSize: 14, fontFamily: "DMSans_700Bold", color: COLORS.primary },
  cardMeta: { fontSize: 14, color: COLORS.textPrimary, fontFamily: "DMSans_700Bold" },
  cardSubMeta: { fontFamily: "DMSans_400Regular", fontSize: 12, color: COLORS.textMuted, marginTop: 3 },
});
