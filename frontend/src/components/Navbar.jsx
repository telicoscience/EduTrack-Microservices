import { useState } from "react";
import { Link, NavLink, useNavigate } from "react-router-dom";
import { useAuth } from "../context/useAuth";
import { getNavigationItems } from "../navigation/roleNavigation";

const ROLE_LABELS = {
  MANAGER: "Direção",
  TEACHER: "Professor",
  STUDENT: "Estudante",
  GUARDIAN: "Responsável",
};

export default function Navbar() {
  const { user, signOut } = useAuth();
  const [open, setOpen] = useState(false);
  const navigate = useNavigate();
  const items = getNavigationItems(user?.role);

  function handleSignOut() {
    setOpen(false);
    signOut();
    navigate("/login");
  }

  return (
    <header className="site-header">
      <a href="#main-content" className="skip-link">
        Pular para o conteúdo principal
      </a>
      <nav aria-label="Navegação principal">
        <div className="nav-inner">
          <Link to="/" onClick={() => setOpen(false)} className="brand">Boletim+</Link>
          {user?.role === "MANAGER" && (
            <button
              className="school-menu"
              type="button"
              aria-expanded={open}
              aria-controls="school-links"
              onClick={() => setOpen(!open)}
            >
              {open ? "Fechar" : "Menu"}
            </button>
          )}
          <div id="school-links" className={open ? "nav-links expanded" : "nav-links"}>
            {items.map((item) => (
              <NavLink onClick={() => setOpen(false)} key={item.to} to={item.to} end={item.end}>
                {item.label}
              </NavLink>
            ))}
          </div>
          {user ? (
            <div className="nav-user">
              <span className="nav-identity" title={user.email}>
                <span className="badge nav-role-badge">{ROLE_LABELS[user.role] || user.role}</span>
              </span>
              <button type="button" className="nav-signout" onClick={handleSignOut}>
                Sair
              </button>
            </div>
          ) : (
            <NavLink to="/login" className="nav-signin">Entrar</NavLink>
          )}
        </div>
      </nav>
    </header>
  );
}
