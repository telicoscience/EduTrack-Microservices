// Boletim+ design tokens aligned with EduTrack Orbit
// and WCAG 2.1 AA contrast (>= 4.5:1 normal text) & touch-target (>= 44pt) guidelines.

export const COLORS = {
  mint: "#65E4BF",
  amber: "#FFBE50",
  headerBg: "#214CDB",
  headerText: "#FFFFFF",
  headerMuted: "#DFF1FF",
  headerAction: "#CBF9EF",

  canvasBg: "#F6F8FC",
  cardBg: "#FFFFFF",
  cardBorder: "#E3E8F2",
  divider: "#E3E8F2",

  textPrimary: "#14234A",
  textMuted: "#536488",

  primary: "#214CDB",
  primaryDark: "#1536A4",
  primarySoftBg: "#EDF2FF",
  primarySoftText: "#1536A4",

  successBg: "#DCFCE7",
  successText: "#065F46",

  warningBg: "#FEF0C7",
  warningText: "#713F12",

  dangerBg: "#FFF1F2",
  dangerText: "#9F1239",

  inputBorder: "#9FB1C2",
  inputBg: "#FFFFFF",
};

export const SPACING = {
  xs: 6,
  sm: 10,
  md: 16,
  lg: 22,
  xl: 28,
};

export const TOUCH_TARGET = {
  minHeight: 44,
  primaryButtonHeight: 48,
};

export const RADII = {
  sm: 12,
  md: 20,
  lg: 24,
  pill: 999,
};

export const TYPOGRAPHY = {
  displayFamily: "SpaceGrotesk_700Bold",
  bodyRegular: "DMSans_400Regular",
  bodyBold: "DMSans_700Bold",
  sizes: {
    xs: 12,
    sm: 13,
    base: 15,
    lg: 19,
    xl: 25,
    hero: 26,
  },
};

export const BREAKPOINTS = {
  phoneNarrow: 320,
  phone: 360,
  tablet: 700,
  desktopCompact: 1100,
  desktopWide: 1440,
};
