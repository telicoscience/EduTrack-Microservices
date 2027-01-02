import OrbitHeader from "../components/OrbitHeader";
import { useRef, useState } from "react";
import { useLocation, useNavigate } from "react-router-dom";
import { useAuth } from "../context/useAuth";
import { useI18n } from "../i18n/I18nContext";
import { getSafeReturnPath } from "../navigation/roleNavigation";

const ENABLE_DEMO_ACCOUNTS =
  import.meta.env.VITE_ENABLE_DEMO_ACCOUNTS === "true" ||
  (import.meta.env.DEV && import.meta.env.VITE_ENABLE_DEMO_ACCOUNTS !== "false");

const SYNTHETIC_DEV_ACCOUNTS = ENABLE_DEMO_ACCOUNTS
  ? [
      { role: "MANAGER", label: "Direção / Gestão", email: "manager@edutrack.local", password: "Manager123!" },
      { role: "TEACHER", label: "Professor", email: "teacher@edutrack.local", password: "Teacher123!" },
      { role: "STUDENT", label: "Estudante", email: "student@edutrack.local", password: "Student123!" },
      { role: "GUARDIAN", label: "Responsável", email: "guardian@edutrack.local", password: "Guardian123!" },
    ]
  : [];

const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

export default function LoginPage() {
  const { user, signIn, signOut } = useAuth();
  const { t } = useI18n();
  const navigate = useNavigate();
  const location = useLocation();
  const emailRef = useRef(null);
  const passwordRef = useRef(null);

  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [showPassword, setShowPassword] = useState(false);
  const [sharedDevice, setSharedDevice] = useState(false);
  const [fieldErrors, setFieldErrors] = useState({});
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState("");

  const returnFrom = location.state?.from;

  async function handleSubmit(event) {
    event.preventDefault();
    const trimmedEmail = email.trim();
    const nextErrors = {};

    if (!trimmedEmail) {
      nextErrors.email = t("auth.emailRequired");
    } else if (!EMAIL_PATTERN.test(trimmedEmail)) {
      nextErrors.email = t("auth.emailInvalid");
    }

    if (!password) {
      nextErrors.password = t("auth.passwordRequired");
    }

    if (Object.keys(nextErrors).length > 0) {
      setFieldErrors(nextErrors);
      setError(t("auth.reviewFields"));
      if (nextErrors.email) {
        emailRef.current?.focus();
      } else if (nextErrors.password) {
        passwordRef.current?.focus();
      }
      return;
    }

    setFieldErrors({});
    setSubmitting(true);
    setError("");
    try {
      const session = await signIn(trimmedEmail, password, { sharedDevice });
      const destination = getSafeReturnPath(returnFrom, session?.user?.role);
      navigate(destination, { replace: true });
    } catch (err) {
      setError(err.message || "Não foi possível entrar. Verifique e-mail e senha e tente novamente.");
      passwordRef.current?.focus();
    } finally {
      setSubmitting(false);
    }
  }

  function fillSyntheticAccount(account) {
    setEmail(account.email);
    setPassword(account.password);
    setFieldErrors({});
    setError("");
  }

  return (
    <section className="access-layout">
      <OrbitHeader
        heading="p"
        role="Portal escolar"
        title="Boas-vindas ao Boletim+"
        subtitle="Diário escolar, notas, frequência e supervisão em um só lugar."
      />
      <div className="access-form">
        <h1>{t("common.signIn")}</h1>
        <p id="login-email-hint">{t("auth.loginSubtitle")}</p>

        {user && !submitting && (
          <div className="card" style={{ marginBottom: 20 }}>
            <p>
              Sessão ativa: <strong>{user.fullName}</strong> ({user.email}){" "}
              <span className="badge">{user.role}</span>
            </p>
            <button type="button" className="button secondary" onClick={signOut}>
              Sair da sessão atual
            </button>
          </div>
        )}

        <form
          className="card"
          onSubmit={handleSubmit}
          aria-label="Formulário de acesso"
          aria-busy={submitting}
          noValidate
        >
          <div className="form-grid">
            <div className="field-group">
              <label htmlFor="login-email">{t("auth.emailLabel")} *</label>
              <input
                ref={emailRef}
                id="login-email"
                name="email"
                type="email"
                autoComplete="username"
                required
                aria-invalid={Boolean(fieldErrors.email)}
                aria-describedby={fieldErrors.email ? "login-email-error" : "login-email-hint"}
                value={email}
                onChange={(e) => {
                  setEmail(e.target.value);
                  if (fieldErrors.email) setFieldErrors((prev) => ({ ...prev, email: "" }));
                }}
              />
              {fieldErrors.email && (
                <span id="login-email-error" className="field-error" role="alert">
                  {fieldErrors.email}
                </span>
              )}
            </div>

            <div className="field-group">
              <label htmlFor="login-password">{t("auth.passwordLabel")} *</label>
              <div className="password-field">
                <input
                  ref={passwordRef}
                  id="login-password"
                  name="password"
                  type={showPassword ? "text" : "password"}
                  autoComplete="current-password"
                  required
                  aria-invalid={Boolean(fieldErrors.password)}
                  aria-describedby={fieldErrors.password ? "login-password-error" : undefined}
                  value={password}
                  onChange={(e) => {
                    setPassword(e.target.value);
                    if (fieldErrors.password) setFieldErrors((prev) => ({ ...prev, password: "" }));
                  }}
                />
                <button
                  type="button"
                  className="button secondary password-toggle"
                  aria-pressed={showPassword}
                  aria-controls="login-password"
                  onClick={() => setShowPassword((prev) => !prev)}
                >
                  {showPassword ? "Ocultar" : "Mostrar"}
                </button>
              </div>
              {fieldErrors.password && (
                <span id="login-password-error" className="field-error" role="alert">
                  {fieldErrors.password}
                </span>
              )}
            </div>
          </div>

          <label
            htmlFor="login-shared-device"
            style={{ display: "flex", alignItems: "flex-start", gap: 8, margin: "12px 0" }}
          >
            <input
              id="login-shared-device"
              name="sharedDevice"
              type="checkbox"
              checked={sharedDevice}
              onChange={(e) => setSharedDevice(e.target.checked)}
              style={{ width: "auto", marginTop: 4 }}
            />
            <span>
              <strong>Computador compartilhado</strong> — manter sessão e rascunhos apenas em memória, sem gravar dados neste navegador.
            </span>
          </label>

          {error && (
            <p role="alert" className="error load-error">
              {error}
            </p>
          )}

          <div className="actions">
            <button type="submit" className="button" disabled={submitting}>
              {submitting ? "Entrando…" : "Entrar"}
            </button>
          </div>
        </form>

        {ENABLE_DEMO_ACCOUNTS && SYNTHETIC_DEV_ACCOUNTS.length > 0 && (
          <section className="demo" aria-labelledby="dev-accounts-heading">
            <h2 id="dev-accounts-heading">Contas sintéticas de demonstração</h2>
            <p>Escolha um perfil fictício para preencher o formulário de teste local.</p>
            <div className="actions">
              {SYNTHETIC_DEV_ACCOUNTS.map((acc) => (
                <button
                  key={acc.role}
                  type="button"
                  className="button secondary"
                  onClick={() => fillSyntheticAccount(acc)}
                  aria-label={`Preencher conta de ${acc.label}`}
                >
                  {acc.label}
                </button>
              ))}
            </div>
          </section>
        )}
      </div>
    </section>
  );
}
