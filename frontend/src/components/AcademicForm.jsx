import { useState } from "react";

export default function AcademicForm({ action, save, refresh, disabled, children }) {
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [message, setMessage] = useState("");

  async function submit(event) {
    event.preventDefault();
    const form = event.currentTarget;
    const values = Object.fromEntries(new FormData(form));
    setBusy(true);
    setError("");
    setMessage("");
    try {
      await save(values);
      form.reset();
      setMessage("Saved.");
      refresh();
    } catch (error) {
      setError(error.message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <form onSubmit={submit} onChange={() => setMessage("")}>
      <fieldset className="academic-fields" disabled={busy || disabled}>
        {children}
        <button className="button">{busy ? "Saving…" : action}</button>
      </fieldset>
      {message && <p className="success" role="status">{message}</p>}
      {error && <p className="error" role="alert">{error}</p>}
    </form>
  );
}
