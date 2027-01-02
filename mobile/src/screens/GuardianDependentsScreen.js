import React, { useCallback, useEffect, useState } from "react";
import { Pressable, ScrollView, StyleSheet, Text, View } from "react-native";
import { BoletimHeader } from "../components/BoletimHeader";
import { Banner, FooterNote, LoadingBlock, PrimaryButton } from "../components/UiPrimitives";
import { getAccessibleStudents, getMyActiveDependents } from "../api/boletimApi";
import { useAuth } from "../context/AuthContext";
import { COLORS, RADII, SPACING, TOUCH_TARGET } from "../theme/tokens";

export function GuardianDependentsScreen({ onSelectDependent, onOpenCommunications, onSignOut }) {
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
          studentName: student?.name || rel.studentName || `Student #${rel.studentId}`,
          grade: student?.grade || "",
          classGroup: student?.classGroup || "",
          relationshipType: rel.relationshipType,
          accessScope: rel.accessScope,
        };
      });
      setDependents(list);
    } catch (err) {
      setError(err.message || "Could not load your linked students.");
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    const task = setTimeout(loadDependents, 0);
    return () => clearTimeout(task);
  }, [loadDependents]);

  return (
    <View style={styles.screen}>
      <BoletimHeader role="GUARDIAN" onSignOut={onSignOut} />
      <ScrollView contentContainerStyle={styles.content}>
        <Text style={styles.title} accessibilityRole="header">
          My Students
        </Text>
        <Text style={styles.subtitle}>{user?.fullName || user?.email}</Text>

        {loading ? <LoadingBlock message="Checking active links…" /> : null}

        {!loading && error ? (
          <View>
            <Banner title="Access unavailable" message={error} tone="danger" role="alert" />
            <PrimaryButton label="Try again" onPress={loadDependents} secondary />
          </View>
        ) : null}

        {!loading && !error ? (
          <>
            {dependents.length === 0 ? (
              <Banner
                title="No linked students"
                message="Contact your school to check your account links."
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
                    accessibilityLabel={`Open report card for ${dep.studentName}`}
                  >
                    <View style={styles.row}>
                      <Text style={styles.name}>{dep.studentName}</Text>
                      <Text style={styles.openText}>Open</Text>
                    </View>
                    <Text style={styles.meta}>
                      {classLabel ? `${classLabel} • ` : ""}View report card
                    </Text>
                  </Pressable>
                );
              })
            )}

            <Banner
              title="Check the student’s name"
              message="Switching students clears the previous report."
              tone="info"
            />

            <PrimaryButton label="Refresh list" onPress={loadDependents} secondary />
          </>
        ) : null}

        {onOpenCommunications ? (
          <PrimaryButton
            label="Comunicados, alertas e agenda escolar"
            onPress={onOpenCommunications}
            accessibilityLabel="Abrir comunicados da escola, alertas e agenda do calendário escolar"
          />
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
  name: { fontSize: 17, fontFamily: "DMSans_700Bold", color: COLORS.textPrimary, flex: 1 },
  openText: { fontSize: 14, fontFamily: "DMSans_700Bold", color: COLORS.primary },
  meta: { fontFamily: "DMSans_400Regular", fontSize: 13, color: COLORS.textMuted },
});
