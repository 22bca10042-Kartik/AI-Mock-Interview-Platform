import { Link, useLocation, useNavigate } from "react-router-dom";
import { useState, useEffect, useRef } from "react";
import { Sparkles, LogOut, User, ChevronDown, Crown, LayoutDashboard, ClipboardCheck } from "lucide-react";
import { BRAND_NAME } from "../config/brand";
import { getDisplayName, getPhotoUrl, getStoredUser } from "../services/userService";
import { fetchNewPaymentCount } from "../services/billingService";
import ThemeToggle from "./ThemeToggle";

function Navbar() {
  const [interviewRunning, setInterviewRunning] = useState(
    sessionStorage.getItem("interviewRunning") === "true" ||
      sessionStorage.getItem("textInterviewRunning") === "true"
  );
  const [user, setUser] = useState(getStoredUser);
  const [menuOpen, setMenuOpen] = useState(false);
  const [pendingCount, setPendingCount] = useState(0);
  const menuRef = useRef(null);
  const navigate = useNavigate();
  const location = useLocation();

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

  const displayName = getDisplayName(user);
  const photoUrl = getPhotoUrl(user?.profilePhotoUrl);
  const onDashboard = location.pathname.startsWith("/dashboard");
  const onApprovals = location.pathname.startsWith("/payment-approvals");
  const isOwner = !!user?.owner;

  useEffect(() => {
    if (!isOwner || !localStorage.getItem("token")) {
      setPendingCount(0);
      return;
    }
    let cancelled = false;
    const loadCount = async () => {
      try {
        const data = await fetchNewPaymentCount();
        if (!cancelled) setPendingCount(Number(data.count) || 0);
      } catch {
        if (!cancelled) setPendingCount(0);
      }
    };
    loadCount();
    const t = setInterval(loadCount, 30000);
    const onFocus = () => loadCount();
    window.addEventListener("focus", onFocus);
    return () => {
      cancelled = true;
      clearInterval(t);
      window.removeEventListener("focus", onFocus);
    };
  }, [isOwner, location.pathname]);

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
        <Link
          to="/dashboard"
          className={`nav-link nav-dashboard-btn${onDashboard ? " active" : ""}${
            interviewRunning ? " disabled" : ""
          }`}
          onClick={(e) => {
            if (interviewRunning) {
              e.preventDefault();
              alert("Finish the interview before leaving.");
            }
          }}
        >
          <LayoutDashboard size={16} />
          Dashboard
        </Link>

        {isOwner && (
          <Link
            to="/payment-approvals"
            className={`nav-link nav-approvals-btn${onApprovals ? " active" : ""}`}
          >
            <ClipboardCheck size={16} />
            Payment approvals
            {pendingCount > 0 && (
              <span className="nav-notif-badge" aria-label={`${pendingCount} new`}>
                {pendingCount > 99 ? "99+" : pendingCount}
              </span>
            )}
          </Link>
        )}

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
            {(user?.pro || user?.owner) && <span className="nav-pro-pill">PRO</span>}
            <ChevronDown size={16} className={`nav-chevron${menuOpen ? " open" : ""}`} />
          </button>

          {menuOpen && (
            <div className="nav-dropdown">
              <div className="nav-dropdown-header">
                <strong>{displayName}</strong>
                <span>{user?.email}</span>
                {user?.owner && <span className="nav-owner-tag">Owner · free Career Pro</span>}
              </div>
              <Link to="/profile" className="nav-dropdown-item" onClick={() => setMenuOpen(false)}>
                <User size={16} />
                Profile &amp; Settings
              </Link>
              <Link to="/pricing" className="nav-dropdown-item" onClick={() => setMenuOpen(false)}>
                <Crown size={16} />
                {user?.pro || user?.owner ? "Manage plan" : "Upgrade to Pro"}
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
