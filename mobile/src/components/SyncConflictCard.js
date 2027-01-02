import React from "react";
import { StyleSheet, Text, View } from "react-native";
import { PrimaryButton } from "./UiPrimitives";
import { useI18n } from "../i18n/I18nContext";
import { COLORS, RADII, SPACING } from "../theme/tokens";

export function SyncConflictCard({ title, localSummary, serverSummary, onKeepServer, onApplyMine }) {
  const { t } = useI18n();
  return (
    <View style={styles.card} accessibilityRole="alert">
      <Text style={styles.heading}>{title || t("offline.conflictTitle")}</Text>
      <Text style={styles.line}>Local draft: {localSummary}</Text>
      <Text style={styles.line}>Server value: {serverSummary}</Text>
      <View style={styles.actions}>
        <View style={styles.half}>
          <PrimaryButton label={t("offline.keepServer")} onPress={onKeepServer} secondary />
        </View>
        <View style={styles.half}>
          <PrimaryButton label={t("offline.keepMine")} onPress={onApplyMine} />
        </View>
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  card: {
    backgroundColor: COLORS.warningBg,
    borderRadius: RADII.md,
    borderWidth: 1,
    borderColor: COLORS.warningText,
    padding: SPACING.md,
    marginBottom: SPACING.md,
  },
  heading: { fontFamily: "DMSans_700Bold", fontSize: 15, color: COLORS.warningText, marginBottom: 4 },
  line: { fontFamily: "DMSans_400Regular", fontSize: 13, color: COLORS.textPrimary, marginBottom: 4 },
  actions: { flexDirection: "row", gap: 8, marginTop: SPACING.sm },
  half: { flex: 1 },
});
