import React, { useCallback, useEffect, useState } from "react";
import { Pressable, ScrollView, StyleSheet, Text, View } from "react-native";
import { BoletimHeader } from "../components/BoletimHeader";
import { Banner, FooterNote, LoadingBlock, PrimaryButton } from "../components/UiPrimitives";
import { getAccessibleStudents, getMyActiveDependents } from "../api/boletimApi";
import { useAuth } from "../context/AuthContext";
import { COLORS, RADII, SPACING, TOUCH_TARGET } from "../theme/tokens";

export function GuardianDependentsScreen({ onSelectDependent, onSignOut }) {
  const { user } = useAuth();
  const [dependents, setDependents] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");

  const loadDependents = useCallback(async () => {
    setLoading(true);
    setError("");
    try {
      const [relationships, students] = await Promise.all([
        getMyActiveDependents(),
        getAccessibleStudents().catch(() => []),
      ]);
      const studentMap = new Map(students.map((s) => [s.id, s]));
      const list = relationships.map((rel) => {
        const student = studentMap.get(rel.studentId);
        return {
          studentId: rel.studentId,
          studentName: student?.name || rel.studentName || `Estudante #${rel.studentId}`,
          grade: student?.grade || "",
          classGroup: student?.classGroup || "",
          relationshipType: rel.relationshipType,
          accessScope: rel.accessScope,
        };
      });
      setDependents(list);
    } catch (err) {
      setError(err.message || "Não foi possível carregar seus dependentes vinculados.");
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadDependents();
  }, [loadDependents]);

  return (
    <View style={styles.screen}>
      <BoletimHeader role="GUARDIAN" onSignOut={onSignOut} />
      <ScrollView contentContainerStyle={styles.content}>
        <Text style={styles.title} accessibilityRole="header">
          Meus dependentes
        </Text>
        <Text style={styles.subtitle}>{user?.fullName || user?.email}</Text>

        {loading ? <LoadingBlock message="Verificando vínculos ativos…" /> : null}

        {!loading && error ? (
          <View>
            <Banner title="Acesso indisponível" message={error} tone="danger" role="alert" />
            <PrimaryButton label="Tentar novamente" onPress={loadDependents} secondary />
          </View>
        ) : null}

        {!loading && !error ? (
          <>
            {dependents.length === 0 ? (
              <Banner
                title="Nenhum dependente ativo vinculado"
                message="Não há vínculos ativos de responsável para esta conta. Se um vínculo foi revogado ou ainda não cadastrado, procure a secretaria escolar."
                tone="warning"
              />
            ) : (
              dependents.map((dep) => {
                const classLabel = [dep.grade, dep.classGroup].filter(Boolean).join(" • ");
                return (
                  <Pressable
                    key={dep.studentId}
                    onPress={() => onSelectDependent(dep, dependents)}
                    style={({ pressed }) => [styles.card, pressed && styles.pressed]}
                    accessibilityRole="button"
                    accessibilityLabel={`Abrir boletim de ${dep.studentName}`}
                  >
                    <View style={styles.row}>
                      <Text style={styles.name}>{dep.studentName}</Text>
                      <Text style={styles.openText}>Abrir</Text>
                    </View>
                    <Text style={styles.meta}>
                      {classLabel ? `${classLabel} • ` : ""}Ver situação acadêmica
                    </Text>
                  </Pressable>
                );
              })
            )}

            <Banner
              title="Confira o nome do estudante"
              message="Verifique sempre de quem são as notas antes de consultar. Ao trocar de dependente, os dados anteriores são limpos imediatamente."
              tone="info"
            />

            <PrimaryButton label="Atualizar lista" onPress={loadDependents} secondary />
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
  card: {
    backgroundColor: COLORS.cardBg,
    borderRadius: RADII.md,
    borderWidth: 1,
    borderColor: COLORS.cardBorder,
    padding: SPACING.md,
    marginBottom: SPACING.sm + 2,
    minHeight: TOUCH_TARGET.minHeight + 34,
    justifyContent: "center",
  },
  pressed: { opacity: 0.78 },
  row: { flexDirection: "row", alignItems: "center", justifyContent: "space-between", marginBottom: 4 },
  name: { fontSize: 17, fontWeight: "700", color: COLORS.textPrimary, flex: 1 },
  openText: { fontSize: 14, fontWeight: "700", color: COLORS.primary },
  meta: { fontSize: 13, color: COLORS.textMuted },
});
