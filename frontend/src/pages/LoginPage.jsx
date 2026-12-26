import { useRef, useState } from "react";
import { useLocation, useNavigate } from "react-router-dom";
import { useAuth } from "../context/useAuth";
import { getSafeReturnPath } from "../navigation/roleNavigation";

const SYNTHETIC_DEV_ACCOUNTS = [
  { role: "MANAGER", email: "manager@edutrack.local", password: "Manager123!" },
  { role: "TEACHER", email: "teacher@edutrack.local", password: "Teacher123!" },
  { role: "STUDENT", email: "student@edutrack.local", password: "Student123!" },
  { role: "GUARDIAN", email: "guardian@edutrack.local", password: "Guardian123!" },
];

const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

export default function LoginPage() {
  const { user, signIn, signOut } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const emailRef = useRef(null);
  const passwordRef = useRef(null);

  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [showPassword, setShowPassword] = useState(false);
  const [fieldErrors, setFieldErrors] = useState({});
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState("");

  const returnFrom = location.state?.from;

  async function handleSubmit(event) {
    event.preventDefault();
    const trimmedEmail = email.trim();
    const nextErrors = {};

    if (!trimmedEmail) {
      nextErrors.email = "Enter your email address.";
    } else if (!EMAIL_PATTERN.test(trimmedEmail)) {
      nextErrors.email = "Enter a valid email address (for example, teacher@edutrack.local).";
    }

    if (!password) {
      nextErrors.password = "Enter your password.";
    }

    if (Object.keys(nextErrors).length > 0) {
      setFieldErrors(nextErrors);
      setError("Check the highlighted fields and try again.");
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
      const session = await signIn(trimmedEmail, password);
      const destination = getSafeReturnPath(returnFrom, session?.user?.role);
      navigate(destination, { replace: true });
    } catch (err) {
      setError(err.message || "Unable to sign in. Verify your email and password and try again.");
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
    <section>
      <div className="page-header">
        <div>
          <h1>Sign In</h1>
          <p className="hint">
            Authenticate with EduTrack Identity Service to open your role-specific workspace.
          </p>
        </div>
      </div>

      {user && !submitting && (
        <div className="card" style={{ marginBottom: 20 }}>
          <p>
            Signed in as <strong>{user.fullName}</strong> ({user.email}){" "}
            <span className="badge">{user.role}</span>
          </p>
          <button type="button" className="button secondary" onClick={signOut}>
            Sign out of current session
          </button>
        </div>
      )}

      <form
        className="card"
        onSubmit={handleSubmit}
        aria-label="Sign in form"
        aria-busy={submitting}
        noValidate
      >
        <div className="form-grid">
          <div className="field-group">
            <label htmlFor="login-email">Email *</label>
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
            <span id="login-email-hint" className="field-hint">
              Use your school account email (synthetic accounts only in local dev).
            </span>
            {fieldErrors.email && (
              <span id="login-email-error" className="field-error" role="alert">
                {fieldErrors.email}
              </span>
            )}
          </div>

          <div className="field-group">
            <label htmlFor="login-password">Password *</label>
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
                {showPassword ? "Hide" : "Show"}
              </button>
            </div>
            {fieldErrors.password && (
              <span id="login-password-error" className="field-error" role="alert">
                {fieldErrors.password}
              </span>
            )}
          </div>
        </div>

        {error && (
          <p role="alert" className="error load-error">
            {error}
          </p>
        )}

        <div className="actions">
          <button type="submit" className="button" disabled={submitting}>
            {submitting ? "Signing in…" : "Sign in"}
          </button>
        </div>
      </form>

      <section className="card" style={{ marginTop: 20 }} aria-labelledby="dev-accounts-heading">
        <h2 id="dev-accounts-heading">Synthetic Development Accounts</h2>
        <p className="hint">
          For local development and authorization testing only (seeded when <code>identity_db</code> is empty).
        </p>
        <div className="actions">
          {SYNTHETIC_DEV_ACCOUNTS.map((acc) => (
            <button
              key={acc.role}
              type="button"
              className="button secondary"
              onClick={() => fillSyntheticAccount(acc)}
            >
              Fill {acc.role}
            </button>
          ))}
        </div>
      </section>
    </section>
  );
}
