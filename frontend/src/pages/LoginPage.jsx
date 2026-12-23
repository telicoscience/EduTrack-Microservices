import { useState } from "react";
import { useNavigate } from "react-router-dom";
import { useAuth } from "../context/useAuth";

const SYNTHETIC_DEV_ACCOUNTS = [
  { role: "MANAGER", email: "manager@edutrack.local", password: "Manager123!" },
  { role: "TEACHER", email: "teacher@edutrack.local", password: "Teacher123!" },
  { role: "STUDENT", email: "student@edutrack.local", password: "Student123!" },
  { role: "GUARDIAN", email: "guardian@edutrack.local", password: "Guardian123!" },
];

export default function LoginPage() {
  const { user, signIn, signOut } = useAuth();
  const navigate = useNavigate();
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState("");

  async function handleSubmit(event) {
    event.preventDefault();
    setSubmitting(true);
    setError("");
    try {
      await signIn(email, password);
      navigate("/");
    } catch (err) {
      setError(err.message);
    } finally {
      setSubmitting(false);
    }
  }

  function fillSyntheticAccount(account) {
    setEmail(account.email);
    setPassword(account.password);
    setError("");
  }

  return (
    <section>
      <div className="page-header">
        <div>
          <h1>Sign In</h1>
          <p className="hint">Authenticate with EduTrack Identity Service to access protected academic APIs.</p>
        </div>
      </div>

      {user && (
        <div className="card" style={{ marginBottom: 20 }}>
          <p>
            Signed in as <strong>{user.fullName}</strong> ({user.email}){" "}
            <span className="badge">{user.role}</span>
          </p>
          <button type="button" className="button secondary" onClick={signOut}>Sign out</button>
        </div>
      )}

      <form className="card" onSubmit={handleSubmit} aria-label="Sign in form">
        <div className="form-grid">
          <label htmlFor="login-email">
            Email
            <input
              id="login-email"
              name="email"
              type="email"
              autoComplete="username"
              required
              value={email}
              onChange={e => setEmail(e.target.value)}
            />
          </label>
          <label htmlFor="login-password">
            Password
            <input
              id="login-password"
              name="password"
              type="password"
              autoComplete="current-password"
              required
              value={password}
              onChange={e => setPassword(e.target.value)}
            />
          </label>
        </div>

        {error && <p role="alert" className="error">{error}</p>}

        <div className="actions">
          <button type="submit" className="button" disabled={submitting}>
            {submitting ? "Signing in…" : "Sign in"}
          </button>
        </div>
      </form>

      <section className="card" style={{ marginTop: 20 }}>
        <h2>Synthetic Development Accounts</h2>
        <p className="hint">
          For local development and authorization testing only (seeded when <code>identity_db</code> is empty).
        </p>
        <div className="actions">
          {SYNTHETIC_DEV_ACCOUNTS.map(acc => (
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
