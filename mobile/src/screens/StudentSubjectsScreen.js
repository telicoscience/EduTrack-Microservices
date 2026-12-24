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
      setError(err.message || "Não foi possível carregar suas disciplinas.");
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadData();
  }, [loadData]);

  return (
    <View style={styles.screen}>
      <BoletimHeader role="STUDENT" onSignOut={onSignOut} />
      <ScrollView contentContainerStyle={styles.content}>
        <Text style={styles.title} accessibilityRole="header">
          Minhas disciplinas
        </Text>
        {student ? (
          <Text style={styles.subtitle}>
            {student.name}
            {student.grade ? ` • ${student.grade}` : ""}
            {student.registration ? ` • Matrícula ${student.registration}` : ""}
          </Text>
        ) : null}

        <Banner
          title="Acompanhamento de notas"
          message="Apenas notas publicadas aparecem no boletim. Médias parciais permanecem provisórias até o fechamento de todas as avaliações."
          tone="info"
        />

        {loading ? <LoadingBlock message="Carregando seu boletim…" /> : null}

        {!loading && error ? (
          <View>
            <Banner title="Erro ao carregar boletim" message={error} tone="danger" role="alert" />
            <PrimaryButton label="Tentar novamente" onPress={loadData} secondary />
          </View>
        ) : null}

        {!loading && !error && reportCard ? (
          <>
            {reportCard.subjects?.length === 0 ? (
              <Banner
                title="Sem notas publicadas ainda"
                message="Quando seus professores publicarem avaliações, suas disciplinas e médias aparecerão aqui."
                tone="info"
              />
            ) : (
              reportCard.subjects.map((entry) => {
                const subjectName = subjectNames.get(entry.subjectId) || `Disciplina #${entry.subjectId}`;
                const periodLabel = periodNames.get(entry.academicPeriodId) || `Período #${entry.academicPeriodId}`;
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
                    accessibilityLabel={`${subjectName}, média ${formatScore(entry.finalAverage, 1)}, ${res.label}, tocar para detalhes`}
                  >
                    <View style={styles.cardHeader}>
                      <Text style={styles.subjectName}>{subjectName}</Text>
                      <Text style={styles.detailsLink}>Detalhes</Text>
                    </View>
                    <Text style={styles.cardMeta}>
                      Média {pub.shortLabel.toLowerCase()}: {formatScore(entry.finalAverage, 1)} • {res.label}
                    </Text>
                    <Text style={styles.cardSubMeta}>
                      {periodLabel} • {entry.gradedCount} lançada(s)
                      {entry.missingCount > 0 ? ` • ${entry.missingCount} pendente(s)` : ""}
                    </Text>
                  </Pressable>
                );
              })
            )}

            <View style={{ marginTop: SPACING.sm }}>
              <PrimaryButton label="Atualizar boletim" onPress={loadData} secondary />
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
  title: { fontSize: 26, fontWeight: "800", color: COLORS.textPrimary },
  subtitle: { fontSize: 14, color: COLORS.textMuted, marginTop: 4, marginBottom: SPACING.md },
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
  subjectName: { fontSize: 17, fontWeight: "700", color: COLORS.textPrimary, flex: 1 },
  detailsLink: { fontSize: 14, fontWeight: "700", color: COLORS.primary },
  cardMeta: { fontSize: 14, color: COLORS.textPrimary, fontWeight: "600" },
  cardSubMeta: { fontSize: 12, color: COLORS.textMuted, marginTop: 3 },
});
