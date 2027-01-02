import React, { useState } from "react";
import { Pressable, ScrollView, StyleSheet, Text, View } from "react-native";
import { BoletimHeader } from "../components/BoletimHeader";
import { Banner, FooterNote, Pill } from "../components/UiPrimitives";
import {
  formatScore,
  translateAcademicResult,
  translatePublicationStatus,
} from "../domain/academicHelpers";
import { COLORS, RADII, SPACING, TOUCH_TARGET } from "../theme/tokens";

export function SubjectReportDetailScreen({
  role,
  studentName,
  periodLabel,
  subjectName,
  entry,
  onBack,
  onSignOut,
}) {
  const [showFormula, setShowFormula] = useState(false);
  const resultMeta = translateAcademicResult(entry.academicResult);
  const pubMeta = translatePublicationStatus(entry.publicationStatus);
  const grades = entry.grades || [];
  const regularGrades = grades.filter((g) => g.activityType !== "RECOVERY");
  const scoredRegularGrades = regularGrades.filter((g) => !g.excused && g.score !== null && g.score !== undefined);
  const excusedRegularGrades = regularGrades.filter((g) => Boolean(g.excused));
  const recoveryGrades = grades.filter((g) => g.activityType === "RECOVERY");
  const isWeighted = entry.policy?.averageStrategy !== "ARITHMETIC_AVERAGE";
  const weightSum = scoredRegularGrades.reduce((acc, g) => acc + Number(g.activityWeight ?? 1), 0);

  const summaryBg =
    resultMeta.tone === "success"
      ? COLORS.successBg
      : resultMeta.tone === "warning"
      ? COLORS.warningBg
      : resultMeta.tone === "danger"
      ? COLORS.dangerBg
      : COLORS.primarySoftBg;

  const summaryAccent =
    resultMeta.tone === "success"
      ? COLORS.primary
      : resultMeta.tone === "warning"
      ? COLORS.warningText
      : resultMeta.tone === "danger"
      ? COLORS.dangerText
      : COLORS.primarySoftText;

  return (
    <View style={styles.screen}>
      <BoletimHeader role={role} onBack={onBack} onSignOut={onSignOut} />
      <ScrollView contentContainerStyle={styles.content}>
        <Text style={styles.title} accessibilityRole="header">
          {subjectName}
        </Text>
        <Text style={styles.subtitle}>
          {studentName} • {periodLabel}
        </Text>

        <View style={styles.pillRow}>
          <Pill label={resultMeta.label} tone={resultMeta.tone} />
          <Pill label={pubMeta.label} tone={pubMeta.tone} />
        </View>

        <View style={[styles.summaryCard, { backgroundColor: summaryBg }]} accessibilityRole="summary">
          <Text style={styles.summaryLabel}>Final average</Text>
          <Text style={[styles.bigScore, { color: summaryAccent }]}>
            {formatScore(entry.finalAverage, 2)}
          </Text>
          <Text style={styles.summaryMeta}>
            {resultMeta.label} • Passing score:{" "}
            {entry.policy?.passingScore !== null && entry.policy?.passingScore !== undefined
              ? `${formatScore(entry.policy.passingScore, 1)}${entry.policy?.scaleMode === "PERCENTAGE" ? "%" : ""}`
              : "—"}
          </Text>
          {entry.recoveryScore !== null && entry.recoveryScore !== undefined ? (
            <Text style={styles.summaryMeta}>
              Regular average: {formatScore(entry.regularAverage, 2)} • Recovery:{" "}
              {formatScore(entry.recoveryScore, 2)}
            </Text>
          ) : null}
        </View>

        <View style={styles.card}>
          <Pressable
            onPress={() => setShowFormula((prev) => !prev)}
            style={styles.formulaToggle}
            accessibilityRole="button"
            accessibilityState={{ expanded: showFormula }}
          >
            <Text style={styles.formulaToggleText}>
              {showFormula ? "Ocultar: Como minha média foi calculada? ▲" : "Como minha média foi calculada? ▼"}
            </Text>
          </Pressable>
          {showFormula ? (
            <View style={styles.formulaBody}>
              {scoredRegularGrades.length > 0 ? (
                <Text style={styles.policyLine}>
                  Cálculo com seus valores publicados:{" "}
                  {isWeighted
                    ? `(${scoredRegularGrades.map((g) => `${formatScore(g.score, 2)} × ${g.activityWeight ?? 1}`).join(" + ")}) ÷ ${weightSum} = ${formatScore(entry.regularAverage, 2)}`
                    : `(${scoredRegularGrades.map((g) => formatScore(g.score, 2)).join(" + ")}) ÷ ${scoredRegularGrades.length} = ${formatScore(entry.regularAverage, 2)}`}
                </Text>
              ) : (
                <Text style={styles.policyLine}>
                  Ainda não há avaliações regulares publicadas com nota para o cálculo.
                </Text>
              )}
              {excusedRegularGrades.length > 0 ? (
                <Text style={styles.policyLine}>
                  {excusedRegularGrades.length} avaliação(ões) com ausência justificada (Dispensado) não entram no denominador nem penalizam a média.
                </Text>
              ) : null}
              <Text style={styles.policyLine}>
                Apenas notas publicadas aparecem neste boletim; rascunhos do docente permanecem ocultos.
              </Text>
            </View>
          ) : null}
        </View>

        <View style={styles.card}>
          <Text style={styles.sectionHeading}>Published assessments</Text>
          {regularGrades.length === 0 ? (
            <Text style={styles.emptyText}>No regular assessments published this term.</Text>
          ) : (
            regularGrades.map((grade, idx) => (
              <View
                key={grade.id || `${grade.activityId}-${idx}`}
                style={[styles.gradeRow, idx > 0 && styles.gradeRowBorder]}
              >
                <View style={styles.gradeInfo}>
                  <Text style={styles.gradeTitle}>{grade.activityTitle || `Activity #${grade.activityId}`}</Text>
                  <Text style={styles.gradeSub}>
                    {grade.activityType} • Weight {formatScore(grade.activityWeight ?? 1, 1)} • Max.{" "}
                    {formatScore(grade.activityMaxScore ?? 10, 1)}
                    {grade.excused ? " • Dispensado (ausência justificada)" : ""}
                  </Text>
                </View>
                <Text
                  style={styles.gradeScore}
                  accessibilityLabel={
                    grade.excused
                      ? "Dispensado por ausência justificada"
                      : grade.score === null || grade.score === undefined
                        ? "Pending grade"
                        : `Grade ${formatScore(grade.score, 1)}`
                  }
                >
                  {grade.excused ? "Disp." : formatScore(grade.score, 1)}
                </Text>
              </View>
            ))
          )}
        </View>

        {recoveryGrades.length > 0 ? (
          <View style={styles.card}>
            <Text style={styles.sectionHeading}>Recovery</Text>
            {recoveryGrades.map((grade, idx) => (
              <View
                key={grade.id || `rec-${idx}`}
                style={[styles.gradeRow, idx > 0 && styles.gradeRowBorder]}
              >
                <View style={styles.gradeInfo}>
                  <Text style={styles.gradeTitle}>{grade.activityTitle || "Recovery assessment"}</Text>
                  <Text style={styles.gradeSub}>
                    Rule: {entry.policy?.recoveryStrategy || "REPLACE_IF_HIGHER"}
                  </Text>
                </View>
                <Text style={styles.gradeScore}>{formatScore(grade.score, 1)}</Text>
              </View>
            ))}
          </View>
        ) : null}

        <Banner
          title={`${pubMeta.label} (${entry.gradedCount} graded • ${entry.missingCount} pending • ${entry.zeroCount} zeros)`}
          message={
            entry.missingCount > 0
              ? "Pending grades (—) only count as zero if the school policy requires it."
              : "All recorded grades are included under school policy."
          }
          tone={entry.missingCount > 0 ? "warning" : "info"}
        />

        {entry.policy ? (
          <View style={styles.card}>
            <Text style={styles.sectionHeading}>Grading policy</Text>
            <Text style={styles.policyLine}>
              {entry.policy.name} ({entry.policy.code} v{entry.policy.policyVersion})
            </Text>
            <Text style={styles.policyLine}>
              Calculation: {entry.policy.averageStrategy} • Rounding: {entry.policy.roundingStrategy} (
              {entry.policy.roundingScale} decimal places)
            </Text>
            <Text style={styles.policyLine}>
              Count missing grades as zero? {entry.policy.missingGradeAsZero ? "Yes" : "No"}
            </Text>
          </View>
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
  subtitle: { fontFamily: "DMSans_400Regular", fontSize: 14, color: COLORS.textMuted, marginTop: 4, marginBottom: SPACING.sm + 4 },
  pillRow: { flexDirection: "row", flexWrap: "wrap", gap: 8, marginBottom: SPACING.md },
  summaryCard: {
    borderRadius: RADII.md,
    padding: SPACING.md + 2,
    marginBottom: SPACING.md,
  },
  summaryLabel: { fontSize: 13, color: COLORS.textMuted, fontFamily: "DMSans_700Bold" },
  bigScore: { fontSize: 36, fontFamily: "SpaceGrotesk_700Bold", marginVertical: 4 },
  summaryMeta: { fontFamily: "DMSans_400Regular", fontSize: 13, color: COLORS.textPrimary, marginTop: 2 },
  card: {
    backgroundColor: COLORS.cardBg,
    borderRadius: RADII.md,
    borderWidth: 1,
    borderColor: COLORS.cardBorder,
    padding: SPACING.md,
    marginBottom: SPACING.md,
  },
  sectionHeading: {
    fontSize: 15,
    fontFamily: "DMSans_700Bold",
    color: COLORS.textPrimary,
    marginBottom: SPACING.sm,
  },
  gradeRow: {
    flexDirection: "row",
    alignItems: "center",
    justifyContent: "space-between",
    paddingVertical: 12,
  },
  gradeRowBorder: {
    borderTopWidth: 1,
    borderTopColor: COLORS.divider,
  },
  gradeInfo: { flex: 1, paddingRight: 12 },
  gradeTitle: { fontSize: 15, fontFamily: "DMSans_700Bold", color: COLORS.textPrimary },
  gradeSub: { fontFamily: "DMSans_400Regular", fontSize: 12, color: COLORS.textMuted, marginTop: 2 },
  gradeScore: { fontSize: 17, fontFamily: "DMSans_700Bold", color: COLORS.primary },
  emptyText: { fontFamily: "DMSans_400Regular", fontSize: 14, color: COLORS.textMuted },
  policyLine: { fontFamily: "DMSans_400Regular", fontSize: 13, color: COLORS.textMuted, marginTop: 3 },
  formulaToggle: { minHeight: TOUCH_TARGET.minHeight, justifyContent: "center" },
  formulaToggleText: { fontSize: 14, fontFamily: "DMSans_700Bold", color: COLORS.primary },
  formulaBody: { marginTop: 6, paddingTop: 8, borderTopWidth: 1, borderTopColor: COLORS.divider },
});
