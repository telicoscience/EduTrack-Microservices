import React, { useState } from "react";
import { Pressable, ScrollView, StyleSheet, Text, TextInput, View } from "react-native";
import { BoletimHeader } from "../components/BoletimHeader";
import { Banner, FooterNote, PrimaryButton } from "../components/UiPrimitives";
import { useAuth } from "../context/AuthContext";
import { getApiHost, setApiHost } from "../api/config";
import { COLORS, RADII, SPACING, TOUCH_TARGET } from "../theme/tokens";

const SYNTHETIC_PROFILES = [
  {
    role: "TEACHER",
    title: "Professor — Prof. Helena Costa",
    email: "teacher@edutrack.local",
    password: "Teacher123!",
  },
  {
    role: "STUDENT",
    title: "Estudante — Lucas Almeida",
    email: "student@edutrack.local",
    password: "Student123!",
  },
  {
    role: "GUARDIAN",
    title: "Responsável — Maria Almeida",
    email: "guardian@edutrack.local",
    password: "Guardian123!",
  },
];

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
      setError("Informe e-mail e senha para autenticar.");
      return;
    }
    setSubmitting(true);
    setError("");
    try {
      await signIn(email, password);
    } catch (err) {
      setError(err.message || "Falha ao autenticar.");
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
    setHostSavedNote(`Endereço atualizado para http://${saved}:8081..8085`);
  }

  return (
    <View style={styles.screen}>
      <BoletimHeader />
      <ScrollView contentContainerStyle={styles.content} keyboardShouldPersistTaps="handled">
        <Text style={styles.title} accessibilityRole="header">
          Entrar no Boletim+
        </Text>
        <Text style={styles.subtitle}>
          Autentique-se com sua conta EduTrack ou preencha uma conta sintética de desenvolvimento.
        </Text>

        <View style={styles.card}>
          <Text style={styles.label} nativeID="email-label">
            E-mail
          </Text>
          <TextInput
            value={email}
            onChangeText={setEmail}
            placeholder="nome@edutrack.local"
            placeholderTextColor={COLORS.textMuted}
            autoCapitalize="none"
            autoCorrect={false}
            keyboardType="email-address"
            style={styles.input}
            accessibilityLabel="E-mail"
            accessibilityLabelledBy="email-label"
          />

          <Text style={[styles.label, { marginTop: SPACING.md }]} nativeID="password-label">
            Senha
          </Text>
          <TextInput
            value={password}
            onChangeText={setPassword}
            placeholder="Digite sua senha"
            placeholderTextColor={COLORS.textMuted}
            secureTextEntry
            style={styles.input}
            accessibilityLabel="Senha"
            accessibilityLabelledBy="password-label"
            onSubmitEditing={handleSubmit}
          />

          {error ? (
            <View style={{ marginTop: SPACING.md }}>
              <Banner title="Não foi possível entrar" message={error} tone="danger" role="alert" />
            </View>
          ) : null}

          <View style={{ marginTop: SPACING.md }}>
            <PrimaryButton
              label={submitting ? "Entrando…" : "Entrar"}
              onPress={handleSubmit}
              disabled={submitting}
              accessibilityHint="Envia suas credenciais para o Identity Service"
            />
          </View>
        </View>

        <Banner
          title="CONTAS SINTÉTICAS DE DESENVOLVIMENTO"
          message="Diferente do protótipo estático do Figma, a autenticação valida a senha no Identity Service (JWT). Toque em um cartão abaixo apenas para preencher as credenciais sintéticas."
          tone="info"
        />

        {SYNTHETIC_PROFILES.map((account) => (
          <Pressable
            key={account.role}
            onPress={() => applySyntheticAccount(account)}
            style={({ pressed }) => [styles.profileCard, pressed && styles.pressed]}
            accessibilityRole="button"
            accessibilityLabel={`Preencher credenciais de ${account.title}`}
            accessibilityHint="Preenche o formulário acima com a conta de demonstração"
          >
            <Text style={styles.profileTitle}>{account.title}</Text>
            <Text style={styles.profileEmail}>{account.email}</Text>
            <Text style={styles.profileAction}>Preencher credenciais ›</Text>
          </Pressable>
        ))}

        <Pressable
          onPress={() => setShowHostConfig((prev) => !prev)}
          style={styles.hostToggle}
          accessibilityRole="button"
          accessibilityLabel="Configurar endereço da API para celular ou emulador"
        >
          <Text style={styles.hostToggleText}>
            {showHostConfig ? "Ocultar configuração da API ▲" : "Configurar endereço da API (Expo Go / Emulador) ▼"}
          </Text>
        </Pressable>

        {showHostConfig ? (
          <View style={styles.card}>
            <Text style={styles.label}>Host dos microsserviços</Text>
            <Text style={styles.helperText}>
              Use localhost na Web/iOS, 10.0.2.2 no Android Emulator ou o IP da sua rede local no Expo Go.
            </Text>
            <TextInput
              value={hostInput}
              onChangeText={setHostInput}
              placeholder="localhost"
              autoCapitalize="none"
              autoCorrect={false}
              style={styles.input}
              accessibilityLabel="Host dos microsserviços"
            />
            {hostSavedNote ? <Text style={styles.savedNote}>{hostSavedNote}</Text> : null}
            <View style={{ marginTop: SPACING.sm }}>
              <PrimaryButton label="Aplicar host" onPress={handleSaveHost} secondary />
            </View>
          </View>
        ) : null}

        <FooterNote />
      </ScrollView>
    </View>
  );
}

const styles = StyleSheet.create({
  screen: {
    flex: 1,
    backgroundColor: COLORS.canvasBg,
  },
  content: {
    padding: SPACING.md,
    maxWidth: 520,
    width: "100%",
    alignSelf: "center",
  },
  title: {
    fontSize: 26,
    fontWeight: "800",
    color: COLORS.textPrimary,
    marginBottom: 6,
  },
  subtitle: {
    fontSize: 14,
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
    fontWeight: "700",
    color: COLORS.textPrimary,
    marginBottom: 6,
  },
  helperText: {
    fontSize: 13,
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
    fontSize: 15,
    color: COLORS.textPrimary,
    backgroundColor: COLORS.inputBg,
  },
  profileCard: {
    backgroundColor: COLORS.cardBg,
    borderRadius: RADII.md,
    borderWidth: 1,
    borderColor: COLORS.cardBorder,
    padding: SPACING.md,
    marginBottom: SPACING.sm + 2,
    minHeight: 84,
    justifyContent: "center",
  },
  pressed: {
    opacity: 0.78,
  },
  profileTitle: {
    fontSize: 16,
    fontWeight: "700",
    color: COLORS.textPrimary,
  },
  profileEmail: {
    fontSize: 13,
    color: COLORS.textMuted,
    marginTop: 2,
  },
  profileAction: {
    fontSize: 14,
    fontWeight: "700",
    color: COLORS.primary,
    marginTop: 8,
  },
  hostToggle: {
    minHeight: TOUCH_TARGET.minHeight,
    justifyContent: "center",
    alignItems: "center",
    marginVertical: 4,
  },
  hostToggleText: {
    color: COLORS.primary,
    fontSize: 13,
    fontWeight: "700",
  },
  savedNote: {
    marginTop: 8,
    color: COLORS.successText,
    fontSize: 13,
    fontWeight: "600",
  },
});
