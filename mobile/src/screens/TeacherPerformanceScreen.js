import React, { useCallback, useEffect, useState } from "react";
import { ScrollView, StyleSheet, Text, View } from "react-native";
import { BoletimHeader } from "../components/BoletimHeader";
import { Banner, FooterNote, LoadingBlock, Pill, PrimaryButton } from "../components/UiPrimitives";
import {
  getAccessibleStudents,
  getActivitiesForContext,
  getClassroomEnrollments,
  getGrades,
} from "../api/boletimApi";
import { formatScore, summarizeClassPerformance } from "../domain/academicHelpers";
import { COLORS, RADII, SPACING } from "../theme/tokens";

export function TeacherPerformanceScreen({ assignment, onBack, onSignOut }) {
  const [summary, setSummary] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");

  const loadPerformance = useCallback(async () => {
    setLoading(true);
    setError("");
    try {
      const [enrollments, students, activities, grades] = await Promise.all([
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
        getGrades({
          classroomId: assignment.classroomId,
          subjectId: assignment.subjectId,
          academicPeriodId: assignment.academicPeriodId,
        }),
      ]);

      const studentsById = new Map(students.map((s) => [s.id, s]));
      const activeActivities = activities.filter((a) => a.status !== "CANCELLED");
      setSummary(summarizeClassPerformance(enrollments, studentsById, grades, activeActivities.length));
    } catch (err) {
      setError(err.message || "Não foi possível calcular o desempenho da turma.");
    } finally {
      setLoading(false);
    }
  }, [assignment]);

  useEffect(() => {
    loadPerformance();
  }, [loadPerformance]);

  return (
    <View style={styles.screen}>
      <BoletimHeader role="TEACHER" onBack={onBack} onSignOut={onSignOut} />
      <ScrollView contentContainerStyle={styles.content}>
        <Text style={styles.title} accessibilityRole="header">
          Desempenho da turma
        </Text>
        <Text style={styles.subtitle}>
          Turma {assignment.classroomName || `#${assignment.classroomId}`} •{" "}
          {assignment.subjectName || assignment.subjectCode} •{" "}
          {assignment.academicPeriodName || assignment.academicPeriodCode}
        </Text>

        {loading ? <LoadingBlock message="Consolidando desempenho da turma…" /> : null}

        {!loading && error ? (
          <View>
            <Banner title="Erro ao carregar desempenho" message={error} tone="danger" role="alert" />
            <PrimaryButton label="Tentar novamente" onPress={loadPerformance} secondary />
          </View>
        ) : null}

        {!loading && !error && summary ? (
          <>
            <View style={styles.pillRow}>
              <Pill label={assignment.academicPeriodCode || "Período ativo"} />
              <Pill label={summary.isProvisional ? "Parcial" : "Consolidado"} tone={summary.isProvisional ? "info" : "success"} />
            </View>

            <View style={styles.metricCard} accessibilityRole="summary">
              <Text style={styles.metricLabel}>
                {summary.isProvisional ? "Média parcial da turma" : "Média consolidada da turma"}
              </Text>
              <Text style={styles.bigMetric}>{formatScore(summary.classAverage, 1)}</Text>
              <Text style={styles.metricSub}>
                {summary.isProvisional
                  ? `Resultado provisório • ${summary.studentsWithPendingGrades} estudante(s) com notas pendentes`
                  : "Todas as avaliações registradas"}
              </Text>
            </View>

            {summary.rows.map((row) => (
              <View key={row.studentId} style={styles.studentCard}>
                <View style={styles.rowHeader}>
                  <Text style={styles.studentName}>{row.studentName}</Text>
                  <Text style={styles.studentAvg}>{formatScore(row.average, 1)}</Text>
                </View>
                <Text style={styles.studentMeta}>
                  {row.hasPendingGrades
                    ? `Faltam notas (${row.missingCount} pendente(s)) • Resultado parcial`
                    : `Média registrada: ${formatScore(row.average, 1)} • ${row.gradedCount} avaliação(ões)`}
                  {row.zeroCount > 0 ? ` • ${row.zeroCount} nota(s) zero` : ""}
                </Text>
              </View>
            ))}

            {summary.isProvisional ? (
              <Banner
                title="Resultado provisório"
                message="A situação final só é definida quando todas as avaliações do período forem lançadas e publicadas."
                tone="info"
              />
            ) : null}

            <PrimaryButton label="Atualizar desempenho" onPress={loadPerformance} secondary />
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
  title: { fontSize: 26, fontWeight: "800", color: COLORS.textPrimary },
  subtitle: { fontSize: 14, color: COLORS.textMuted, marginTop: 4, marginBottom: SPACING.sm + 4 },
  pillRow: { flexDirection: "row", flexWrap: "wrap", gap: 8, marginBottom: SPACING.md },
  metricCard: {
    backgroundColor: COLORS.cardBg,
    borderRadius: RADII.md,
    borderWidth: 1,
    borderColor: COLORS.cardBorder,
    padding: SPACING.md + 2,
    marginBottom: SPACING.md,
  },
  metricLabel: { fontSize: 13, color: COLORS.textMuted, fontWeight: "600" },
  bigMetric: { fontSize: 38, fontWeight: "800", color: COLORS.primary, marginVertical: 4 },
  metricSub: { fontSize: 13, color: COLORS.textMuted },
  studentCard: {
    backgroundColor: COLORS.cardBg,
    borderRadius: RADII.md,
    borderWidth: 1,
    borderColor: COLORS.cardBorder,
    padding: SPACING.md,
    marginBottom: SPACING.sm + 2,
  },
  rowHeader: { flexDirection: "row", justifyContent: "space-between", alignItems: "center", marginBottom: 4 },
  studentName: { fontSize: 16, fontWeight: "700", color: COLORS.textPrimary, flex: 1 },
  studentAvg: { fontSize: 16, fontWeight: "800", color: COLORS.primary },
  studentMeta: { fontSize: 13, color: COLORS.textMuted },
});
