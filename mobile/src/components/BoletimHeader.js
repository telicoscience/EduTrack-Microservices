import React from "react";
import { Pressable, StyleSheet, Text, View } from "react-native";
import { COLORS, SPACING, TOUCH_TARGET } from "../theme/tokens";
import { translateRole } from "../domain/academicHelpers";

export function BoletimHeader({ role, onBack, onSignOut }) {
  const roleLabel = role ? translateRole(role) : "ACESSO";

  return (
    <View style={styles.header} accessibilityRole="banner">
      <View style={styles.topRow}>
        <Text style={styles.brand} accessibilityRole="header">
          Boletim+
        </Text>

        <View style={styles.navActions}>
          {onBack ? (
            <Pressable
              onPress={onBack}
              style={({ pressed }) => [styles.headerBtn, pressed && styles.pressed]}
              accessibilityRole="button"
              accessibilityLabel="Voltar para a tela anterior"
              hitSlop={8}
            >
              <Text style={styles.backText}>‹ Voltar</Text>
            </Pressable>
          ) : null}

          {onSignOut ? (
            <Pressable
              onPress={onSignOut}
              style={({ pressed }) => [styles.headerBtn, pressed && styles.pressed]}
              accessibilityRole="button"
              accessibilityLabel="Sair da conta atual"
              hitSlop={8}
            >
              <Text style={styles.accountText}>Sair ›</Text>
            </Pressable>
          ) : null}
        </View>
      </View>

      <View style={styles.subRow}>
        <Text style={styles.subtitle}>EDUTRACK • MOBILE</Text>
        <Text style={styles.roleTag} accessibilityLabel={`Perfil atual: ${roleLabel}`}>
          {roleLabel}
        </Text>
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  header: {
    backgroundColor: COLORS.headerBg,
    paddingHorizontal: SPACING.md,
    paddingTop: SPACING.md,
    paddingBottom: SPACING.sm + 4,
  },
  topRow: {
    flexDirection: "row",
    alignItems: "center",
    justifyContent: "space-between",
    minHeight: TOUCH_TARGET.minHeight,
  },
  brand: {
    color: COLORS.headerText,
    fontSize: 22,
    fontWeight: "800",
    letterSpacing: -0.3,
  },
  navActions: {
    flexDirection: "row",
    alignItems: "center",
    gap: 14,
  },
  headerBtn: {
    minHeight: TOUCH_TARGET.minHeight,
    justifyContent: "center",
    paddingHorizontal: 6,
  },
  pressed: {
    opacity: 0.7,
  },
  backText: {
    color: COLORS.headerAction,
    fontSize: 15,
    fontWeight: "600",
  },
  accountText: {
    color: COLORS.headerText,
    fontSize: 15,
    fontWeight: "600",
  },
  subRow: {
    flexDirection: "row",
    alignItems: "center",
    justifyContent: "space-between",
    marginTop: 2,
  },
  subtitle: {
    color: COLORS.headerMuted,
    fontSize: 11,
    fontWeight: "700",
    letterSpacing: 0.6,
  },
  roleTag: {
    color: COLORS.headerMuted,
    fontSize: 11,
    fontWeight: "700",
    letterSpacing: 0.6,
  },
});
