import { Link, useNavigate } from "react-router-dom";
import { useState, useEffect, useRef } from "react";
import { Sparkles, LogOut, User, ChevronDown } from "lucide-react";
import { BRAND_NAME } from "../config/brand";
import { getDisplayName, getPhotoUrl, getStoredUser } from "../services/userService";
import ThemeToggle from "./ThemeToggle";

function Navbar() {
  const [interviewRunning, setInterviewRunning] = useState(
    sessionStorage.getItem("interviewRunning") === "true" ||
      sessionStorage.getItem("textInterviewRunning") === "true"
  );
  const [user, setUser] = useState(getStoredUser);
  const [menuOpen, setMenuOpen] = useState(false);
  const menuRef = useRef(null);

  useEffect(() => {
    const interval = setInterval(() => {
      setInterviewRunning(
        sessionStorage.getItem("interviewRunning") === "true" ||
          sessionStorage.getItem("textInterviewRunning") === "true"
      );
    }, 300);
    return () => clearInterval(interval);
  }, []);

  useEffect(() => {
    const onUpdate = (e) => setUser(e.detail);
    window.addEventListener("profile-updated", onUpdate);
    return () => window.removeEventListener("profile-updated", onUpdate);
  }, []);

  useEffect(() => {
    const handleClickOutside = (e) => {
      if (menuRef.current && !menuRef.current.contains(e.target)) {
        setMenuOpen(false);
      }
    };
    document.addEventListener("mousedown", handleClickOutside);
    return () => document.removeEventListener("mousedown", handleClickOutside);
  }, []);

  const navigate = useNavigate();
  const displayName = getDisplayName(user);
  const photoUrl = getPhotoUrl(user?.profilePhotoUrl);

  const logout = () => {
    if (
      sessionStorage.getItem("interviewRunning") === "true" ||
      sessionStorage.getItem("textInterviewRunning") === "true"
    ) {
      alert("Finish the interview before leaving.");
      return;
    }
    localStorage.clear();
    sessionStorage.clear();
    navigate("/login");
  };

  return (
    <nav className="navbar">
      <Link to="/dashboard" className="navbar-brand">
        <div className="navbar-brand-icon">
          <Sparkles size={18} color="white" />
        </div>
        {BRAND_NAME}
      </Link>

      <div className="nav-links">
        <ThemeToggle />
        <div className="nav-user-menu" ref={menuRef}>
          <button
            type="button"
            className="nav-user-trigger"
            onClick={() => setMenuOpen((o) => !o)}
            aria-expanded={menuOpen}
          >
            {photoUrl ? (
              <img src={photoUrl} alt="" className="nav-avatar" />
            ) : (
              <div className="nav-avatar nav-avatar-placeholder">
                {(displayName[0] || "U").toUpperCase()}
              </div>
            )}
            <span className="nav-user-name">{displayName}</span>
            <ChevronDown size={16} className={`nav-chevron${menuOpen ? " open" : ""}`} />
          </button>

          {menuOpen && (
            <div className="nav-dropdown">
              <div className="nav-dropdown-header">
                <strong>{displayName}</strong>
                <span>{user?.email}</span>
              </div>
              <Link
                to="/profile"
                className="nav-dropdown-item"
                onClick={() => setMenuOpen(false)}
              >
                <User size={16} />
                Profile &amp; Settings
              </Link>
              <div className="nav-dropdown-divider" />
              <button
                type="button"
                className="nav-dropdown-item danger"
                onClick={logout}
                disabled={interviewRunning}
              >
                <LogOut size={16} />
                Logout
              </button>
            </div>
          )}
        </div>
      </div>
    </nav>
  );
}

export default Navbar;
