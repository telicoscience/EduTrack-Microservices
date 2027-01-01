import React from "react";
import { ActivityIndicator, Pressable, StyleSheet, Text, View } from "react-native";
import { COLORS, RADII, SPACING, TOUCH_TARGET } from "../theme/tokens";

export function Banner({ title, message, tone = "info", role = "text" }) {
  const palette = {
    info: { bg: COLORS.primarySoftBg, title: COLORS.primarySoftText },
    warning: { bg: COLORS.warningBg, title: COLORS.warningText },
    success: { bg: COLORS.successBg, title: COLORS.successText },
    danger: { bg: COLORS.dangerBg, title: COLORS.dangerText },
  }[tone] || { bg: COLORS.primarySoftBg, title: COLORS.primarySoftText };

  return (
    <View
      style={[styles.banner, { backgroundColor: palette.bg }]}
      accessibilityRole={role === "alert" ? "alert" : "summary"}
      accessibilityLiveRegion={role === "alert" ? "assertive" : "polite"}
    >
      {title ? <Text style={[styles.bannerTitle, { color: palette.title }]}>{title}</Text> : null}
      {message ? <Text style={styles.bannerMessage}>{message}</Text> : null}
    </View>
  );
}

export function Pill({ label, tone = "info", onPress, accessibilityLabel }) {
  const bg =
    tone === "warning"
      ? COLORS.warningBg
      : tone === "success"
      ? COLORS.successBg
      : COLORS.primarySoftBg;
  const fg =
    tone === "warning"
      ? COLORS.warningText
      : tone === "success"
      ? COLORS.successText
      : COLORS.primarySoftText;

  if (onPress) {
    return (
      <Pressable
        onPress={onPress}
        style={({ pressed }) => [styles.pill, styles.pillTouch, { backgroundColor: bg }, pressed && styles.pressed]}
        accessibilityRole="button"
        accessibilityLabel={accessibilityLabel || label}
      >
        <Text style={[styles.pillText, { color: fg }]}>{label}</Text>
      </Pressable>
    );
  }
  return (
    <View style={[styles.pill, { backgroundColor: bg }]}>
      <Text style={[styles.pillText, { color: fg }]}>{label}</Text>
    </View>
  );
}

export function PrimaryButton({ label, onPress, disabled = false, secondary = false, accessibilityHint }) {
  return (
    <Pressable
      onPress={onPress}
      disabled={disabled}
      style={({ pressed }) => [
        styles.button,
        secondary ? styles.secondaryButton : styles.primaryButton,
        disabled && styles.disabledButton,
        pressed && !disabled && styles.pressed,
      ]}
      accessibilityRole="button"
      accessibilityLabel={label}
      accessibilityHint={accessibilityHint}
      accessibilityState={{ disabled }}
    >
      <Text style={[styles.buttonText, secondary ? styles.secondaryButtonText : styles.primaryButtonText]}>
        {label}
      </Text>
    </Pressable>
  );
}

export function LoadingBlock({ message = "Loading school records…" }) {
  return (
    <View style={styles.centered} accessibilityLiveRegion="polite">
      <ActivityIndicator size="large" color={COLORS.primary} />
      <Text style={styles.loadingText}>{message}</Text>
    </View>
  );
}

export function EmptyState({ title, message }) {
  return (
    <View style={styles.emptyCard} accessibilityRole="summary">
      {title ? <Text style={styles.emptyTitle}>{title}</Text> : null}
      {message ? <Text style={styles.emptyMessage}>{message}</Text> : null}
    </View>
  );
}

export function FooterNote() {
  return (
    <Text style={styles.footer}>
      Boletim+  ·  EduTrack  ·  Sample data only
    </Text>
  );
}

const styles = StyleSheet.create({
  banner: {
    borderRadius: RADII.md,
    padding: SPACING.md,
    marginBottom: SPACING.md,
  },
  bannerTitle: {
    fontSize: 15,
    fontFamily: "DMSans_700Bold",
    marginBottom: 4,
  },
  bannerMessage: {
    fontFamily: "DMSans_400Regular", fontSize: 14,
    color: COLORS.textPrimary,
    lineHeight: 20,
  },
  pill: {
    paddingHorizontal: 14,
    paddingVertical: 8,
    borderRadius: RADII.pill,
    alignSelf: "flex-start",
  },
  pillTouch: {
    minHeight: TOUCH_TARGET.minHeight,
    justifyContent: "center",
  },
  pillText: {
    fontSize: 13,
    fontFamily: "DMSans_700Bold",
  },
  button: {
    minHeight: TOUCH_TARGET.primaryButtonHeight,
    borderRadius: RADII.pill,
    alignItems: "center",
    justifyContent: "center",
    paddingHorizontal: SPACING.md,
    paddingVertical: 12,
  },
  primaryButton: {
    backgroundColor: COLORS.primary,
  },
  secondaryButton: {
    backgroundColor: COLORS.primarySoftBg,
  },
  disabledButton: {
    opacity: 0.6,
  },
  pressed: {
    opacity: 0.8,
  },
  buttonText: {
    textAlign: "center",
    fontSize: 15,
    fontFamily: "DMSans_700Bold",
  },
  primaryButtonText: {
    color: "#FFFFFF",
  },
  secondaryButtonText: {
    color: COLORS.primary,
  },
  centered: {
    alignItems: "center",
    justifyContent: "center",
    paddingVertical: 40,
    gap: 12,
  },
  loadingText: {
    color: COLORS.textMuted,
    fontFamily: "DMSans_400Regular", fontSize: 14,
  },
  emptyCard: {
    borderRadius: RADII.md,
    borderWidth: 1,
    borderStyle: "dashed",
    borderColor: COLORS.inputBorder,
    backgroundColor: COLORS.canvasBg,
    padding: SPACING.md,
    marginBottom: SPACING.md,
  },
  emptyTitle: {
    fontSize: 15,
    fontFamily: "DMSans_700Bold",
    color: COLORS.textPrimary,
    marginBottom: 4,
  },
  emptyMessage: {
    fontSize: 14,
    fontFamily: "DMSans_400Regular",
    color: COLORS.textMuted,
    lineHeight: 20,
  },
  footer: {
    textAlign: "center",
    color: COLORS.textMuted,
    fontFamily: "DMSans_400Regular", fontSize: 12,
    marginTop: SPACING.lg,
    marginBottom: SPACING.md,
  },
});
