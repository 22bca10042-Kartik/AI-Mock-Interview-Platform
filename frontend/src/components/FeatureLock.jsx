import { Lock, ArrowUpRight } from "lucide-react";
import { useNavigate } from "react-router-dom";
import { FEATURE_LABELS } from "../hooks/usePlanAccess";
import { LIFETIME_DISPLAY } from "../config/plans";

/**
 * Corner status badge on dashboard tiles — keeps card colors visible.
 */
export function FeatureLock({ allowed, featureKey, children, className = "" }) {
  const navigate = useNavigate();
  const label = FEATURE_LABELS[featureKey] || "This feature";
  const alwaysPro = featureKey === "videoInterview" || featureKey === "companyPack";

  if (allowed) {
    return <div className={`feature-lock-wrap allowed ${className}`}>{children}</div>;
  }

  return (
    <div className={`feature-lock-wrap locked ${className}`}>
      {children}
      <button
        type="button"
        className={`feature-lock-badge${alwaysPro ? " pro" : " quota"}`}
        onClick={() => navigate("/pricing")}
        title={`${label} — upgrade to unlock`}
      >
        <Lock size={12} strokeWidth={2.5} />
        {alwaysPro ? "Pro" : "Quota used"}
        <ArrowUpRight size={12} />
      </button>
    </div>
  );
}

export function FeaturePageGate({ allowed, featureKey, children, title, loading = false }) {
  const navigate = useNavigate();
  const label = title || FEATURE_LABELS[featureKey] || "This feature";
  const alwaysPro = featureKey === "videoInterview" || featureKey === "companyPack";

  // Avoid flashing "quota used" while plan status is still loading (esp. for Pro users)
  if (loading) {
    return (
      <div className="feature-page-gate">
        <div className="feature-page-gate-card">
          <p className="dashboard-panel-empty">Loading access…</p>
        </div>
      </div>
    );
  }

  if (allowed) return children;

  return (
    <div className="feature-page-gate">
      <div className="feature-page-gate-card">
        <div className="feature-page-gate-icon">
          <Lock size={28} />
        </div>
        <h2>{alwaysPro ? `${label} needs Pro` : `${label} quota used`}</h2>
        <p>
          {alwaysPro ? (
            <>
              Included in <strong>Career Pro</strong>
              {featureKey === "videoInterview" ? " or a Video Pack" : ""}, and in{" "}
              <strong>Company Pack Lifetime</strong> ({LIFETIME_DISPLAY}).
            </>
          ) : (
            <>
              You&apos;ve used this month&apos;s Free Starter allowance. Upgrade to Career Pro or
              Company Pack Lifetime for unlimited access.
            </>
          )}
        </p>
        <button type="button" className="pricing-btn" onClick={() => navigate("/pricing")}>
          View plans
        </button>
        <button type="button" className="pricing-btn ghost" onClick={() => navigate("/dashboard")}>
          Back to dashboard
        </button>
      </div>
    </div>
  );
}

export default FeatureLock;
