import { useEffect, useRef, useState } from "react";
import { Link, NavLink, useLocation } from "react-router-dom";
import { useI18n } from "../i18n/I18nContext";
import LanguageSwitcher from "./LanguageSwitcher";
import "./ManagerNav.css";

const icons = {
  "/": "M3 3h7v7H3z M14 3h7v7h-7z M3 14h7v7H3z M14 14h7v7h-7z",
  "/students": "M2 9l10-5 10 5-10 5z M6 11v6q6 4 12 0v-6 M22 9v8",
  "/classrooms": "M4 4v16 M9 4v16 M14 5l6 15",
  "/teachers":
    "M3 4h18v16H3z M9 12a2 2 0 1 0 0-4 2 2 0 0 0 0 4 M5 17q4-7 8 0 M15 9h3m-3 4h3",
  "/subjects": "M12 6Q7 3 2 5v14q5-2 10 1 5-3 10-1V5q-5-2-10 1v14",
  "/academic-periods": "M4 5h16v16H4z M8 3v4m8-4v4 M4 10h16 M8 15h8",
  "/calendar": "M4 5h16v16H4z M8 3v4m8-4v4 M4 10h16 M8 15h1m3 0h1m3 0h1",
  "/gradebook": "M6 3h14v18H6z M3 8h5m-5 8h5 M11 9h5m-5 4h5",
  "/analytics": "M5 20V10m7 10V4m7 16v-7",
  "/students/search": "M17 17l5 5 M19 11a8 8 0 1 0-16 0 8 8 0 0 0 16 0",
  "/api-status": "M2 12h5l3-9 4 18 3-9h5",
};

export default function ManagerNav({ items, onSignOut }) {
  const { t } = useI18n();
  const dialog = useRef(null);
  const [open, setOpen] = useState(false);
  const location = useLocation();
  useEffect(() => {
    dialog.current.close();
  }, [location]);
  useEffect(() => {
    const wide = window.matchMedia("(min-width: 1101px)");
    const close = () => dialog.current.close();
    wide.addEventListener("change", close);
    return () => wide.removeEventListener("change", close);
  }, []);
  const links = Object.entries(Object.groupBy(items, (item) => item.group)).map(
    ([group, entries]) => (
      <div key={group}>
        {group && <h2>{group}</h2>}
        {entries.map(({ to, end, label }) => (
          <NavLink
            key={to}
            to={to}
            end={end}
            onClick={() => dialog.current.close()}
          >
            <svg
              width="19"
              height="19"
              viewBox="0 0 24 24"
              fill="none"
              stroke="currentColor"
              strokeWidth="1.8"
              strokeLinejoin="round"
              strokeLinecap="round"
              aria-hidden="true"
            >
              <path d={icons[to]} />
            </svg>
            {label}
          </NavLink>
        ))}
      </div>
    ),
  );
  return (
    <header className="management">
      <a href="#main-content" className="skip-link">
        {t("nav.skipToMain")}
      </a>
      <nav aria-label={t("nav.primaryNavAria")}>
        <button
          type="button"
          className="menu-trigger"
          aria-controls="manager-menu"
          aria-expanded={open}
          onClick={() => {
            dialog.current.showModal();
            setOpen(true);
          }}
        >
          {t("common.menu")}
        </button>
        <Link className="brand" to="/">
          {t("common.brandFull")}
        </Link>
        <div className="rail">{links}</div>
        <div className="manager-account">
          <LanguageSwitcher compact />
          <span>{t("auth.role.MANAGER")}</span>
          <button type="button" onClick={onSignOut}>
            {t("common.signOut")}
          </button>
        </div>
        <dialog
          ref={dialog}
          id="manager-menu"
          aria-label={t("nav.managerMenuAria")}
          onClose={() => setOpen(false)}
        >
          <button type="button" onClick={() => dialog.current.close()}>
            {t("common.close")}
          </button>
          {links}
        </dialog>
      </nav>
    </header>
  );
}
