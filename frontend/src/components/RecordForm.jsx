import { useEffect, useRef, useState } from "react";
import { Link, useNavigate, useParams } from "react-router-dom";
import useResource from "../hooks/useResource";

export default function RecordForm(props) {
  const { id } = useParams();
  return <Editor key={id ?? "new"} id={id} {...props} />;
}

function Editor({ id, title, path, fields, getById, create, update }) {
  const navigate = useNavigate();
  const mounted = useRef(false);
  useEffect(() => {
    mounted.current = true;
    return () => { mounted.current = false; };
  }, []);
  const { loading, data, error } = useResource(id ? getById : null, id);
  const [saving, setSaving] = useState(false);
  const [submitError, setSubmitError] = useState("");
  const heading = `${id ? "Edit" : "Create"} ${title}`;

  async function handleSubmit(event) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    const payload = {};
    for (const { name, type } of fields) {
      const value = form.get(name).trim();
      payload[name] = !value ? null : type === "number" ? Number(value) : value;
    }
    if (!payload.name) {
      setSubmitError("Enter a name.");
      return;
    }

    setSaving(true);
    setSubmitError("");
    try {
      if (id) await update(id, payload);
      else await create(payload);
      if (mounted.current) navigate(path, { replace: true });
    } catch (error) {
      setSubmitError(error.message);
      setSaving(false);
    }
  }

  return (
    <section>
      <Link className="back-link" to={path}>← Back to {title}s</Link>
      <h1>{heading}</h1>
      {loading && <p role="status">Loading…</p>}
      {error && (
        <div className="error load-error" role="alert">
          <svg width="24" height="24" viewBox="0 0 24 24" fill="none"
            stroke="currentColor" strokeWidth="2" aria-hidden="true">
            <path d="M12 3L2 21h20L12 3z M12 9v4 M12 17h.01" />
          </svg>
          {error}
        </div>
      )}
      {!loading && !error && (
        <form onSubmit={handleSubmit} autoComplete="off">
          <p className="hint">Use sample data only. Fields marked * are required.</p>
          <fieldset className="form-grid" disabled={saving}>
            {fields.map(({ name, label, ...attributes }) => (
              <label key={name}>
                {label}{attributes.required && " *"}
                <input name={name} defaultValue={data?.[name] ?? ""} {...attributes} />
              </label>
            ))}
          </fieldset>
          {submitError && <p className="error" role="alert">{submitError}</p>}
          <div className="actions">
            <button className="button" disabled={saving}>
              {saving ? "Saving…" : id ? "Save Changes" : heading}
            </button>
            {!saving && <Link className="button secondary" to={path}>Cancel</Link>}
          </div>
        </form>
      )}
    </section>
  );
}
