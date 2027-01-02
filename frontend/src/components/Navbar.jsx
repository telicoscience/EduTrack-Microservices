import ManagerNav from "./ManagerNav";
import LanguageSwitcher from "./LanguageSwitcher";
import { Link, NavLink, useNavigate } from "react-router-dom";
import { useAuth } from "../context/useAuth";
import { useI18n } from "../i18n/I18nContext";
import { getNavigationItems } from "../navigation/roleNavigation";

export default function Navbar() {
  const { user, signOut } = useAuth();
  const { locale, t } = useI18n();

  const navigate = useNavigate();
  const items = getNavigationItems(user?.role, locale === "pt-BR" ? null : t);

  function handleSignOut() {
    signOut();
    navigate("/login");
  }

  if (user?.role === "MANAGER") return <ManagerNav items={items} onSignOut={handleSignOut} />;

  return (
    <header className="site-header">
      <a href="#main-content" className="skip-link">
        {t("nav.skipToMain")}
      </a>
      <nav aria-label={t("nav.primaryNavAria")}>
        <div className="nav-inner">
          <Link to="/" className="brand">{t("common.brand")}</Link>
          <div className="nav-links">
            {items.map((item) => (
              <NavLink key={item.to} to={item.to} end={item.end}>
                {item.label}
              </NavLink>
            ))}
          </div>
          <div className="nav-user">
            <LanguageSwitcher compact />
            {user ? (
              <>
                <span className="nav-identity" title={user.email}>
                  <span className="badge nav-role-badge">
                    {t(`auth.role.${user.role}`) || user.role}
                  </span>
                </span>
                <button type="button" className="nav-signout" onClick={handleSignOut}>
                  {t("common.signOut")}
                </button>
              </>
            ) : (
              <NavLink to="/login" className="nav-signin">{t("common.signIn")}</NavLink>
            )}
          </div>
        </div>
      </nav>
    </header>
  );
}
