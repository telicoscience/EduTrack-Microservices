import React from "react";
import { Pressable, StyleSheet, Text, View } from "react-native";
import { COLORS, SPACING, TOUCH_TARGET } from "../theme/tokens";
import { useI18n } from "../i18n/I18nContext";

const SHORT_LOCALE_LABEL = {
  "en-US": "EN",
  "pt-BR": "PT",
  es: "ES",
};

export function BoletimHeader({ role, onBack, onSignOut }) {
  const { locale, cycleLocale, t } = useI18n();
  const roleLabel = role ? t(`auth.role.${role}`) : t("common.schoolPortal");
  const localeBadge = SHORT_LOCALE_LABEL[locale] || "EN";

  return (
    <View style={styles.header} accessibilityRole="banner">
      <View style={styles.art} pointerEvents="none" accessible={false}>
        {[0, 14, 28, 42].map(left => <View key={left} style={[styles.ring, { left }]} />)}
        <View style={styles.sun} />
        <View style={styles.moon} />
      </View>
      <View style={styles.topRow}>
        <Text style={styles.brand} accessibilityRole="header">
          {t("common.brand")}
        </Text>

        <View style={styles.navActions}>
          <Pressable
            onPress={cycleLocale}
            style={({ pressed }) => [styles.headerBtn, pressed && styles.pressed]}
            accessibilityRole="button"
            accessibilityLabel={t("common.switchLanguageAria", { locale })}
            hitSlop={8}
          >
            <Text style={styles.localeText}>{localeBadge}</Text>
          </Pressable>

          {onBack ? (
            <Pressable
              onPress={onBack}
              style={({ pressed }) => [styles.headerBtn, pressed && styles.pressed]}
              accessibilityRole="button"
              accessibilityLabel={t("common.backAria")}
              hitSlop={8}
            >
              <Text style={styles.backText}>‹ {t("common.back")}</Text>
            </Pressable>
          ) : null}

          {onSignOut ? (
            <Pressable
              onPress={onSignOut}
              style={({ pressed }) => [styles.headerBtn, pressed && styles.pressed]}
              accessibilityRole="button"
              accessibilityLabel={t("common.signOutAria")}
              hitSlop={8}
            >
              <Text style={styles.accountText}>{t("common.signOut")}</Text>
            </Pressable>
          ) : null}
        </View>
      </View>

      <View style={styles.subRow}>
        <Text style={styles.subtitle}>{t("common.brandSub")}</Text>
        <Text style={styles.roleTag} accessibilityLabel={t("common.currentRoleAria", { role: roleLabel })}>
          {roleLabel}
        </Text>
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  art: { position: "absolute", bottom: -28, left: "34%", width: 116, height: 70 },
  ring: {
    position: "absolute", width: 90, height: 38, top: 16, borderWidth: 1,
    borderColor: "#7190F6", borderRadius: 40, transform: [{ rotate: "-22deg" }],
  },
  sun: { width: 12, height: 12, borderRadius: 6, backgroundColor: COLORS.amber, top: 12, left: 38 },
  moon: { width: 42, height: 42, borderRadius: 21, backgroundColor: COLORS.mint, top: 8, left: 57 },
  header: {
    overflow: "hidden",
    backgroundColor: COLORS.headerBg,
    paddingHorizontal: SPACING.md,
    paddingTop: SPACING.md,
    paddingBottom: SPACING.sm + 4,
  },
  topRow: {
    flexDirection: "row",
    alignItems: "center",
    justifyContent: "space-between",
    flexWrap: "wrap",
    minHeight: TOUCH_TARGET.minHeight,
  },
  brand: {
    color: COLORS.headerText,
    fontSize: 25,
    fontFamily: "SpaceGrotesk_700Bold",
    letterSpacing: -0.3,
  },
  navActions: {
    flexDirection: "row",
    alignItems: "center",
    gap: 6,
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
    fontFamily: "DMSans_700Bold",
  },
  localeText: {
    color: COLORS.headerText,
    fontSize: 12,
    fontFamily: "DMSans_700Bold",
    borderWidth: 1,
    borderColor: "rgba(255,255,255,0.45)",
    borderRadius: 6,
    paddingHorizontal: 8,
    paddingVertical: 4,
  },
  accountText: {
    color: COLORS.headerText,
    fontSize: 15,
    fontFamily: "DMSans_700Bold",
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
    fontFamily: "DMSans_700Bold",
    letterSpacing: 0.6,
  },
  roleTag: {
    color: COLORS.headerMuted,
    fontSize: 11,
    fontFamily: "DMSans_700Bold",
    letterSpacing: 0.6,
  },
});
