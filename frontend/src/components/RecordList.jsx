import { useState } from "react";
import { Link } from "react-router-dom";
import useResource from "../hooks/useResource";
import { useAuth } from "../context/useAuth";

export default function RecordList({ title, path, columns, load, remove, details = false }) {
  const { user } = useAuth();
  const isManager = user?.role === "MANAGER";
  const showActions = details || isManager;
  const { data, loading, error, refresh } = useResource(load);
  const [deleting, setDeleting] = useState(null);
  const [deleteError, setDeleteError] = useState("");

  async function handleDelete(record) {
    if (!window.confirm(`Delete ${title.toLowerCase()} "${record.name}" (ID ${record.id})? This cannot be undone.`)) return;
    setDeleting(record.id);
    setDeleteError("");
    try {
      await remove(record.id);
      refresh();
    } catch (error) {
      setDeleteError(error.message);
    } finally {
      setDeleting(null);
    }
  }

  return (
    <section>
      <div className="page-header">
        <h1>{title}s</h1>
        <div className="actions">
          <button className="button secondary" disabled={loading || deleting !== null}
            onClick={() => { setDeleteError(""); refresh(); }}>Refresh</button>
          {isManager && <Link className="button" to={`${path}/new`}>Add {title}</Link>}
        </div>
      </div>

      {loading && <p role="status">Loading…</p>}
      {(error || deleteError) && <p className="error" role="alert">{error || deleteError}</p>}
      {data?.length === 0 && <p>No {title.toLowerCase()}s registered yet.</p>}
      {data?.length > 0 && (
        <div className="table-container">
          <table className="students-table">
            <thead>
              <tr>
                {Object.entries(columns).map(([key, label]) => <th key={key}>{label}</th>)}
                {showActions && <th className="actions-column">Actions</th>}
              </tr>
            </thead>
            <tbody>
              {data.map(record => (
                <tr key={record.id}>
                  {Object.keys(columns).map(key => <td key={key}>{record[key] ?? "—"}</td>)}
                  {showActions && (
                    <td>
                      <div className="row-actions">
                        {details && <Link to={`${path}/${record.id}`}>View Details</Link>}
                        {isManager && <Link to={`${path}/${record.id}/edit`}>Edit</Link>}
                        {isManager && (
                          <button className="delete" disabled={deleting !== null}
                            onClick={() => handleDelete(record)}>
                            {deleting === record.id ? "Deleting…" : "Delete"}
                          </button>
                        )}
                      </div>
                    </td>
                  )}
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </section>
  );
}
