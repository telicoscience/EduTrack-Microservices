import React, { useEffect, useReducer, useRef, useState } from "react";
import { Pressable, ScrollView, StyleSheet, Text, View } from "react-native";
import { BoletimHeader } from "../components/BoletimHeader";
import { Banner, FooterNote, LoadingBlock, Pill, PrimaryButton } from "../components/UiPrimitives";
import {
  getAcademicPeriods,
  getStudentReportCard,
  getSubjects,
} from "../api/boletimApi";
import {
  buildPeriodNameMap,
  buildSubjectNameMap,
  formatScore,
  guardianReportReducer,
  initialGuardianReportState,
  translateAcademicResult,
} from "../domain/academicHelpers";
import { COLORS, RADII, SPACING, TOUCH_TARGET } from "../theme/tokens";

export function GuardianReportScreen({
  initialDependent,
  allDependents = [],
  onOpenSubject,
  onBack,
  onSignOut,
}) {
  const [state, dispatch] = useReducer(guardianReportReducer, initialGuardianReportState);
  const [subjectNames, setSubjectNames] = useState(new Map());
  const [periodNames, setPeriodNames] = useState(new Map());
  const [showSwitcher, setShowSwitcher] = useState(false);
  const tokenRef = useRef(0);

  function selectDependent(dep) {
    tokenRef.current += 1;
    const reqToken = tokenRef.current;
    // Synchronously clears previous dependent's reportCard before fetching!
    dispatch({ type: "SELECT_DEPENDENT", dependent: dep });
    setShowSwitcher(false);

    Promise.all([
      getStudentReportCard(dep.studentId, { publishedOnly: true }),
      getSubjects().catch(() => []),
      getAcademicPeriods().catch(() => []),
    ])
      .then(([card, subjects, periods]) => {
        setSubjectNames(buildSubjectNameMap(subjects));
        setPeriodNames(buildPeriodNameMap(periods));
        dispatch({ type: "LOAD_SUCCESS", reportCard: card, requestToken: reqToken });
      })
      .catch((err) => {
        dispatch({
          type: "LOAD_ERROR",
          error: err.message || "Não foi possível carregar o boletim deste dependente.",
          requestToken: reqToken,
        });
      });
  }

  useEffect(() => {
    if (initialDependent) {
      selectDependent(initialDependent);
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [initialDependent?.studentId]);

  const activeDep = state.selectedDependent || initialDependent;
  const subjects = state.reportCard?.subjects || [];
  const recoverySubject = subjects.find((s) => s.academicResult === "RECOVERY_REQUIRED");

  return (
    <View style={styles.screen}>
      <BoletimHeader role="GUARDIAN" onBack={onBack} onSignOut={onSignOut} />
      <ScrollView contentContainerStyle={styles.content}>
        <Text style={styles.title} accessibilityRole="header">
          {activeDep?.studentName || "Dependente"}
        </Text>
        <Text style={styles.subtitle}>
          {[activeDep?.grade, activeDep?.classGroup].filter(Boolean).join(" • ") || "Consulta somente leitura"}
        </Text>

        <View style={styles.pillRow}>
          <Pill label={activeDep?.studentName || "Estudante ativo"} tone="info" />
          <Pill
            label={allDependents.length > 1 ? "Trocar aluno" : "Voltar aos dependentes"}
            tone="info"
            onPress={() => (allDependents.length > 1 ? setShowSwitcher((v) => !v) : onBack())}
            accessibilityLabel="Trocar estudante dependente"
          />
        </View>

        {showSwitcher && allDependents.length > 1 ? (
          <View style={styles.switcherCard}>
            <Text style={styles.switcherTitle}>Selecionar outro dependente vinculado:</Text>
            {allDependents.map((dep) => {
              const isSelected = dep.studentId === activeDep?.studentId;
              return (
                <Pressable
                  key={dep.studentId}
                  onPress={() => selectDependent(dep)}
                  style={[styles.switcherOption, isSelected && styles.switcherSelected]}
                  accessibilityRole="button"
                  accessibilityState={{ selected: isSelected }}
                >
                  <Text style={styles.switcherOptionText}>
                    {dep.studentName} {isSelected ? "(ativo)" : ""}
                  </Text>
                </Pressable>
              );
            })}
          </View>
        ) : null}

        {state.loading ? <LoadingBlock message={`Carregando boletim de ${activeDep?.studentName}…`} /> : null}

        {!state.loading && state.error ? (
          <View>
            <Banner title="Não foi possível exibir o boletim" message={state.error} tone="danger" role="alert" />
            <PrimaryButton label="Voltar aos dependentes" onPress={onBack} secondary />
          </View>
        ) : null}

        {!state.loading && !state.error && state.reportCard ? (
          <>
            {recoverySubject ? (
              <Banner
                title={`${subjectNames.get(recoverySubject.subjectId) || `Disciplina #${recoverySubject.subjectId}`} • Média ${formatScore(recoverySubject.finalAverage, 1)}`}
                message="Recuperação necessária segundo a política de aprovação configurada."
                tone="warning"
              />
            ) : null}

            {subjects.length === 0 ? (
              <Banner
                title="Sem notas publicadas"
                message="Este dependente ainda não possui notas publicadas no período atual."
                tone="info"
              />
            ) : (
              subjects.map((entry) => {
                const subjectName = subjectNames.get(entry.subjectId) || `Disciplina #${entry.subjectId}`;
                const periodLabel = periodNames.get(entry.academicPeriodId) || `Período #${entry.academicPeriodId}`;
                const res = translateAcademicResult(entry.academicResult);

                return (
                  <Pressable
                    key={`${entry.academicPeriodId}-${entry.subjectId}`}
                    onPress={() =>
                      onOpenSubject({
                        studentName: activeDep?.studentName || state.reportCard.studentName,
                        periodLabel,
                        subjectName,
                        entry,
                        activeDependent: activeDep,
                      })
                    }
                    style={({ pressed }) => [styles.subjectCard, pressed && styles.pressed]}
                    accessibilityRole="button"
                    accessibilityLabel={`${subjectName}, média ${formatScore(entry.finalAverage, 1)}, ${res.label}`}
                  >
                    <View style={styles.cardHeader}>
                      <Text style={styles.subjectName}>{subjectName}</Text>
                      <Text
                        style={[
                          styles.statusLabel,
                          res.tone === "warning" && { color: COLORS.warningText },
                          res.tone === "danger" && { color: COLORS.dangerText },
                        ]}
                      >
                        {res.label}
                      </Text>
                    </View>
                    <Text style={styles.cardMeta}>
                      Média: {formatScore(entry.finalAverage, 1)} • {periodLabel}
                    </Text>
                  </Pressable>
                );
              })
            )}

            {recoverySubject ? (
              <View style={{ marginTop: SPACING.sm }}>
                <PrimaryButton
                  label={`Ver detalhes de ${subjectNames.get(recoverySubject.subjectId) || "disciplina"}`}
                  onPress={() =>
                    onOpenSubject({
                      studentName: activeDep?.studentName || state.reportCard.studentName,
                      periodLabel:
                        periodNames.get(recoverySubject.academicPeriodId) ||
                        `Período #${recoverySubject.academicPeriodId}`,
                      subjectName:
                        subjectNames.get(recoverySubject.subjectId) || `Disciplina #${recoverySubject.subjectId}`,
                      entry: recoverySubject,
                      activeDependent: activeDep,
                    })
                  }
                />
              </View>
            ) : null}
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
  subtitle: { fontSize: 14, color: COLORS.textMuted, marginTop: 4, marginBottom: SPACING.sm + 4 },
  pillRow: { flexDirection: "row", flexWrap: "wrap", gap: 10, marginBottom: SPACING.md },
  switcherCard: {
    backgroundColor: COLORS.cardBg,
    borderRadius: RADII.md,
    borderWidth: 1,
    borderColor: COLORS.cardBorder,
    padding: SPACING.md,
    marginBottom: SPACING.md,
  },
  switcherTitle: { fontSize: 13, fontWeight: "700", color: COLORS.textMuted, marginBottom: 8 },
  switcherOption: {
    minHeight: TOUCH_TARGET.minHeight,
    justifyContent: "center",
    paddingHorizontal: 12,
    borderRadius: RADII.sm,
    marginBottom: 6,
    backgroundColor: COLORS.canvasBg,
  },
  switcherSelected: {
    backgroundColor: COLORS.primarySoftBg,
  },
  switcherOptionText: { fontSize: 15, fontWeight: "700", color: COLORS.textPrimary },
  subjectCard: {
    backgroundColor: COLORS.cardBg,
    borderRadius: RADII.md,
    borderWidth: 1,
    borderColor: COLORS.cardBorder,
    padding: SPACING.md,
    marginBottom: SPACING.sm + 2,
    minHeight: TOUCH_TARGET.minHeight + 30,
    justifyContent: "center",
  },
  pressed: { opacity: 0.78 },
  cardHeader: { flexDirection: "row", alignItems: "center", justifyContent: "space-between", marginBottom: 4 },
  subjectName: { fontSize: 17, fontWeight: "700", color: COLORS.textPrimary, flex: 1 },
  statusLabel: { fontSize: 13, fontWeight: "700", color: COLORS.primary },
  cardMeta: { fontSize: 13, color: COLORS.textMuted },
});
