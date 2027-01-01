import React, { useState } from "react";
import { KeyboardAvoidingView, Platform, Pressable, ScrollView, StyleSheet, Text, TextInput, View } from "react-native";
import { BoletimHeader } from "../components/BoletimHeader";
import { Banner, FooterNote, PrimaryButton } from "../components/UiPrimitives";
import { useAuth } from "../context/AuthContext";
import { getApiHost, setApiHost } from "../api/config";
import { COLORS, RADII, SPACING, TOUCH_TARGET } from "../theme/tokens";

const ENABLE_DEMO_ACCOUNTS =
  process.env.EXPO_PUBLIC_ENABLE_DEMO_ACCOUNTS === "true" ||
  ((typeof __DEV__ === "undefined" || __DEV__) && process.env.EXPO_PUBLIC_ENABLE_DEMO_ACCOUNTS !== "false");

const SYNTHETIC_PROFILES = ENABLE_DEMO_ACCOUNTS
  ? [
      {
        role: "TEACHER",
        title: "Teacher",
        email: "teacher@edutrack.local",
        password: "Teacher123!",
      },
      {
        role: "STUDENT",
        title: "Student",
        email: "student@edutrack.local",
        password: "Student123!",
      },
      {
        role: "GUARDIAN",
        title: "Guardian",
        email: "guardian@edutrack.local",
        password: "Guardian123!",
      },
    ]
  : [];

export function LoginScreen() {
  const { signIn } = useAuth();
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState("");
  const [showHostConfig, setShowHostConfig] = useState(false);
  const [hostInput, setHostInput] = useState(getApiHost());
  const [hostSavedNote, setHostSavedNote] = useState("");

  async function handleSubmit() {
    if (!email.trim() || !password) {
      setError("Enter your email and password.");
      return;
    }
    setSubmitting(true);
    setError("");
    try {
      await signIn(email, password);
    } catch (err) {
      setError(err.message || "Sign-in failed.");
    } finally {
      setSubmitting(false);
    }
  }

  function applySyntheticAccount(account) {
    setEmail(account.email);
    setPassword(account.password);
    setError("");
  }

  function handleSaveHost() {
    const saved = setApiHost(hostInput);
    setHostInput(saved);
    setHostSavedNote(`API host updated to http://${saved}:8081..8085`);
  }

  return (
    <View style={styles.screen}>
      <BoletimHeader />
      <KeyboardAvoidingView
        style={styles.keyboardAvoid}
        behavior={Platform.OS === "ios" ? "padding" : "height"}
      >
        <ScrollView contentContainerStyle={styles.content} keyboardShouldPersistTaps="handled">
        <Text style={styles.title} accessibilityRole="header">
          Sign In
        </Text>
        <Text style={styles.subtitle}>
          Use your school email and password.
        </Text>

        <View style={styles.card}>
          <Text style={styles.label} nativeID="email-label">
            Email
          </Text>
          <TextInput
            value={email}
            onChangeText={setEmail}
            placeholder="name@edutrack.local"
            placeholderTextColor={COLORS.textMuted}
            autoCapitalize="none"
            autoCorrect={false}
            keyboardType="email-address"
            style={styles.input}
            accessibilityLabel="Email"
            accessibilityLabelledBy="email-label"
          />

          <Text style={[styles.label, { marginTop: SPACING.md }]} nativeID="password-label">
            Password
          </Text>
          <TextInput
            value={password}
            onChangeText={setPassword}
            placeholder="Enter your password"
            placeholderTextColor={COLORS.textMuted}
            secureTextEntry
            style={styles.input}
            accessibilityLabel="Password"
            accessibilityLabelledBy="password-label"
            onSubmitEditing={handleSubmit}
          />

          {error ? (
            <View style={{ marginTop: SPACING.md }}>
              <Banner title="Unable to sign in" message={error} tone="danger" role="alert" />
            </View>
          ) : null}

          <View style={{ marginTop: SPACING.md }}>
            <PrimaryButton
              label={submitting ? "Signing in…" : "Sign in"}
              onPress={handleSubmit}
              disabled={submitting}
              accessibilityHint="Sign in to your school account"
            />
          </View>
        </View>

        {ENABLE_DEMO_ACCOUNTS && SYNTHETIC_PROFILES.length > 0 ? (
          <>
            <Text style={styles.profileTitle} accessibilityRole="header">Demo accounts</Text>
            <Text style={styles.helperText}>Choose a role to fill the form with sample credentials.</Text>
            <View style={styles.profiles}>
              {SYNTHETIC_PROFILES.map(account => (
                <Pressable
                  key={account.role}
                  onPress={() => applySyntheticAccount(account)}
                  style={({ pressed }) => [styles.profileCard, pressed && styles.pressed]}
                  accessibilityRole="button"
                  accessibilityLabel={`Fill credentials for ${account.title}`}
                >
                  <Text style={styles.profileAction}>{account.title}</Text>
                </Pressable>
              ))}
            </View>
          </>
        ) : null}

        <Pressable
          onPress={() => setShowHostConfig((prev) => !prev)}
          style={styles.hostToggle}
          accessibilityRole="button"
          accessibilityLabel="Set the API host for this device"
        >
          <Text style={styles.hostToggleText}>
            {showHostConfig ? "Hide API settings ▲" : "API settings ▼"}
          </Text>
        </Pressable>

        {showHostConfig ? (
          <View style={styles.card}>
            <Text style={styles.label}>API host</Text>
            <Text style={styles.helperText}>
              Use localhost on web or iOS, 10.0.2.2 on Android Emulator or your local IP in Expo Go.
            </Text>
            <TextInput
              value={hostInput}
              onChangeText={setHostInput}
              placeholder="localhost"
              autoCapitalize="none"
              autoCorrect={false}
              style={styles.input}
              accessibilityLabel="API host"
            />
            {hostSavedNote ? <Text style={styles.savedNote}>{hostSavedNote}</Text> : null}
            <View style={{ marginTop: SPACING.sm }}>
              <PrimaryButton label="Apply host" onPress={handleSaveHost} secondary />
            </View>
          </View>
        ) : null}

        <FooterNote />
        </ScrollView>
      </KeyboardAvoidingView>
    </View>
  );
}

const styles = StyleSheet.create({
  screen: {
    flex: 1,
    backgroundColor: COLORS.canvasBg,
  },
  keyboardAvoid: {
    flex: 1,
  },
  content: {
    padding: SPACING.md,
    maxWidth: 520,
    width: "100%",
    alignSelf: "center",
  },
  title: {
    fontSize: 26,
    fontFamily: "SpaceGrotesk_700Bold",
    color: COLORS.textPrimary,
    marginBottom: 6,
  },
  subtitle: {
    fontFamily: "DMSans_400Regular", fontSize: 14,
    color: COLORS.textMuted,
    marginBottom: SPACING.md,
    lineHeight: 20,
  },
  card: {
    backgroundColor: COLORS.cardBg,
    borderRadius: RADII.md,
    borderWidth: 1,
    borderColor: COLORS.cardBorder,
    padding: SPACING.md,
    marginBottom: SPACING.md,
  },
  label: {
    fontSize: 14,
    fontFamily: "DMSans_700Bold",
    color: COLORS.textPrimary,
    marginBottom: 6,
  },
  helperText: {
    fontFamily: "DMSans_400Regular", fontSize: 13,
    color: COLORS.textMuted,
    marginBottom: 8,
    lineHeight: 18,
  },
  input: {
    minHeight: TOUCH_TARGET.minHeight,
    borderWidth: 1.5,
    borderColor: COLORS.inputBorder,
    borderRadius: RADII.sm,
    paddingHorizontal: 12,
    paddingVertical: 10,
    fontFamily: "DMSans_400Regular", fontSize: 15,
    color: COLORS.textPrimary,
    backgroundColor: COLORS.inputBg,
  },
  profiles: { flexDirection: "row", flexWrap: "wrap", gap: 8, marginVertical: 10 },
  profileCard: {
    backgroundColor: COLORS.primarySoftBg,
    borderRadius: RADII.pill,
    minHeight: TOUCH_TARGET.minHeight,
    paddingHorizontal: 12,
    alignItems: "center",
    justifyContent: "center",
    flexGrow: 1,
  },
  profileTitle: { fontSize: 19, fontFamily: "SpaceGrotesk_700Bold", color: COLORS.textPrimary },
  profileAction: { fontSize: 14, fontFamily: "DMSans_700Bold", color: COLORS.primary },
  pressed: { opacity: 0.78 },
  hostToggle: {
    minHeight: TOUCH_TARGET.minHeight,
    justifyContent: "center",
    alignItems: "center",
    marginVertical: 4,
  },
  hostToggleText: {
    color: COLORS.primary,
    fontSize: 13,
    fontFamily: "DMSans_700Bold",
  },
  savedNote: {
    marginTop: 8,
    color: COLORS.successText,
    fontSize: 13,
    fontFamily: "DMSans_700Bold",
  },
});
