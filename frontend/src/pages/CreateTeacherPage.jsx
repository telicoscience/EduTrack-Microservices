import { useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import { createTeacher } from "../api/AcademicApi";

export default function CreateTeacherPage() {
  const navigate = useNavigate();
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState("");

  async function submit(event) {
    event.preventDefault();
    if (saving) return;
    const values = Object.fromEntries(new FormData(event.currentTarget));
    setSaving(true);
    setError("");
    try {
      const teacher = await createTeacher(values);
      navigate("/teachers", { replace: true, state: { createdTeacherId: teacher.id } });
    } catch (err) {
      if (err.message.startsWith("Teacher already exists with employeeCode:")) {
        setError("This employee code is already registered. Check the code or open the teacher directory.");
      } else if (err.message.startsWith("Teacher already exists with email:")) {
        setError("This email is already registered. Check the address or open the teacher directory.");
      } else {
        setError(err.message);
      }
      setSaving(false);
    }
  }

  return (
    <section>
      <Link className="back-link" to="/teachers">← Back to Teachers</Link>
      <h1>Add Teacher</h1>
      <p>This creates an active academic record. It does not create a sign-in account.</p>
      <form onSubmit={submit}>
        <fieldset className="form-grid" disabled={saving}>
          <label>Full name
            <input name="name" required maxLength={150} pattern=".*\S.*" title="Enter a name." />
          </label>
          <label>Employee code
            <input name="employeeCode" required maxLength={32} pattern=".*\S.*" title="Enter an employee code." />
          </label>
          <label>Email
            <input name="email" type="email" required maxLength={160} />
          </label>
          <label>Specialization (optional)
            <input name="specialization" maxLength={120} />
          </label>
        </fieldset>
        {error && <p role="alert" className="error">{error}</p>}
        <div className="actions">
          <button className="button" disabled={saving}>{saving ? "Saving…" : "Save Teacher"}</button>
          <Link className="button secondary" to="/teachers">Cancel</Link>
        </div>
      </form>
    </section>
  );
}
