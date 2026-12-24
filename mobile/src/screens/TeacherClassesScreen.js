import React, { useCallback, useEffect, useState } from "react";
import { ScrollView, StyleSheet, Text, View } from "react-native";
import { BoletimHeader } from "../components/BoletimHeader";
import { Banner, FooterNote, LoadingBlock, Pill, PrimaryButton } from "../components/UiPrimitives";
import { getMyTeachingAssignments } from "../api/boletimApi";
import { useAuth } from "../context/AuthContext";
import { COLORS, RADII, SPACING } from "../theme/tokens";

export function TeacherClassesScreen({ onOpenGrades, onOpenPerformance, onSignOut }) {
  const { user } = useAuth();
  const [assignments, setAssignments] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");

  const loadAssignments = useCallback(async () => {
    setLoading(true);
    setError("");
    try {
      const list = await getMyTeachingAssignments();
      setAssignments(list);
    } catch (err) {
      setError(err.message || "Não foi possível carregar suas atribuições docentes.");
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadAssignments();
  }, [loadAssignments]);

  return (
    <View style={styles.screen}>
      <BoletimHeader role="TEACHER" onSignOut={onSignOut} />
      <ScrollView contentContainerStyle={styles.content}>
        <Text style={styles.title} accessibilityRole="header">
          Minhas turmas
        </Text>
        <Text style={styles.subtitle}>{user?.fullName || user?.email}</Text>

        {loading ? <LoadingBlock message="Carregando suas turmas atribuídas…" /> : null}

        {!loading && error ? (
          <View>
            <Banner title="Erro ao carregar turmas" message={error} tone="danger" role="alert" />
            <PrimaryButton label="Tentar novamente" onPress={loadAssignments} secondary />
          </View>
        ) : null}

        {!loading && !error ? (
          <>
            {assignments.length === 0 ? (
              <Banner
                title="Nenhuma atribuição ativa encontrada"
                message="Solicite à coordenação o vínculo da sua conta docente a uma turma, disciplina e período letivo no classroom-service."
                tone="warning"
              />
            ) : (
              assignments.map((assignment) => (
                <View key={assignment.id} style={styles.card}>
                  <View style={styles.pillRow}>
                    <Pill label={assignment.academicPeriodCode || `Período #${assignment.academicPeriodId}`} />
                    {assignment.schoolCode ? <Pill label={assignment.schoolCode} /> : null}
                  </View>

                  <Text style={styles.cardTitle}>
                    Turma {assignment.classroomName || `#${assignment.classroomId}`} •{" "}
                    {assignment.subjectName || assignment.subjectCode || `Disciplina #${assignment.subjectId}`}
                  </Text>
                  <Text style={styles.cardMeta}>
                    {assignment.academicPeriodName || `Período #${assignment.academicPeriodId}`}
                    {assignment.weeklyHours ? ` • ${assignment.weeklyHours}h/semana` : ""}
                  </Text>

                  <View style={styles.buttonRow}>
                    <View style={styles.buttonHalf}>
                      <PrimaryButton
                        label="Lançar notas"
                        onPress={() => onOpenGrades(assignment)}
                        accessibilityHint="Abre o lançamento de notas para esta turma e disciplina"
                      />
                    </View>
                    <View style={styles.buttonHalf}>
                      <PrimaryButton
                        label="Desempenho"
                        onPress={() => onOpenPerformance(assignment)}
                        secondary
                        accessibilityHint="Visualiza média parcial e pendências da turma"
                      />
                    </View>
                  </View>
                </View>
              ))
            )}

            <PrimaryButton label="Atualizar turmas" onPress={loadAssignments} secondary />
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
  subtitle: { fontSize: 14, color: COLORS.textMuted, marginTop: 4, marginBottom: SPACING.md },
  card: {
    backgroundColor: COLORS.cardBg,
    borderRadius: RADII.md,
    borderWidth: 1,
    borderColor: COLORS.cardBorder,
    padding: SPACING.md,
    marginBottom: SPACING.md,
  },
  pillRow: { flexDirection: "row", flexWrap: "wrap", gap: 8, marginBottom: SPACING.sm },
  cardTitle: { fontSize: 17, fontWeight: "700", color: COLORS.textPrimary },
  cardMeta: { fontSize: 13, color: COLORS.textMuted, marginTop: 3, marginBottom: SPACING.md },
  buttonRow: { flexDirection: "row", gap: 10 },
  buttonHalf: { flex: 1 },
});
