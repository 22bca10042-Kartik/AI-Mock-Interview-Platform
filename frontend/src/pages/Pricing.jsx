import { useEffect, useMemo, useState, useRef } from "react";
import { useNavigate, useSearchParams } from "react-router-dom";
import {
  Briefcase,
  Check,
  Crown,
  Infinity as InfinityIcon,
  Sparkles,
  Video,
  X,
  Zap,
} from "lucide-react";
import AppLayout from "../components/AppLayout";
import {
  fetchPlans,
  fetchBillingStatus,
  startUpiPayment,
  submitUpiUtr,
} from "../services/billingService";
import { getStoredUser } from "../services/userService";
import { LIFETIME_DISPLAY, LIFETIME_PLAN_CODE } from "../config/plans";
import "../auth.css";

const FALLBACK_PLANS = [
  {
    code: "PRO_MONTHLY",
    name: "Career Pro Monthly",
    displayAmount: "₹699",
    description: "Unlimited practice for 30 days — text, video, coding, and resume AI.",
    features: [
      "Unlimited text practice",
      "Unlimited live video",
      "Coding + resume AI",
      "Priority AI coaching",
      "Full interview history",
    ],
  },
  {
    code: "PRO_YEARLY",
    name: "Career Pro Yearly",
    displayAmount: "₹4,999",
    description: "Full Career Pro for 12 months — best for placement season.",
    features: [
      "Everything in Monthly",
      "12 months full access",
      "Best value vs monthly",
      "Placement-season ready",
      "Priority AI coaching",
    ],
  },
  {
    code: "VIDEO_PACK_5",
    name: "Video Interview Pack",
    displayAmount: "₹499",
    description: "5 proctor-style live video sessions. Credits never expire.",
    features: [
      "5 live video interviews",
      "Proctor-style feedback",
      "Works on Free Starter",
      "Credits never expire",
    ],
  },
  {
    code: LIFETIME_PLAN_CODE,
    name: "Company Pack Lifetime",
    displayAmount: LIFETIME_DISPLAY,
    description: "Pay once — full Career Pro forever.",
    features: [
      "Lifetime Career Pro",
      "Unlimited interviews forever",
      "Coding + resume AI forever",
      "Live video included",
      "No renewals — pay once",
    ],
    lifetime: true,
  },
];

function mergePlans(apiPlans) {
  const byCode = new Map((apiPlans || []).map((p) => [p.code, p]));
  return FALLBACK_PLANS.map((fallback) => {
    const api = byCode.get(fallback.code);
    if (!api) return fallback;
    return {
      ...fallback,
      ...api,
      features: api.features?.length ? api.features : fallback.features,
      name: api.name || fallback.name,
      displayAmount: api.displayAmount || fallback.displayAmount,
      description: api.description || fallback.description,
    };
  });
}

function planLabel(code) {
  switch (code) {
    case "PRO_MONTHLY":
      return "Career Pro Monthly";
    case "PRO_YEARLY":
      return "Career Pro Yearly";
    case "COMPANY_PACK_LIFETIME":
      return "Lifetime Access";
    case "VIDEO_PACK_5":
      return "Video Interview Pack";
    default:
      return code || "Free";
  }
}

function Pricing() {
  const navigate = useNavigate();
  const [searchParams, setSearchParams] = useSearchParams();
  const user = getStoredUser();
  const [signupFlow] = useState(() => searchParams.get("fromSignup") === "1");
  const [apiPlans, setApiPlans] = useState([]);
  const [status, setStatus] = useState(() => user?.planStatus || null);
  const [statusReady, setStatusReady] = useState(false);
  const [loading, setLoading] = useState("");
  const [message, setMessage] = useState("");
  const [error, setError] = useState("");
  const [freeLimits, setFreeLimits] = useState(null);
  const [upiCheckout, setUpiCheckout] = useState(null);
  const [pendingResult, setPendingResult] = useState(null);
  const [utr, setUtr] = useState("");
  const [submittingUtr, setSubmittingUtr] = useState(false);
  const [checkoutHandled, setCheckoutHandled] = useState(false);
  const paymentStartRef = useRef(false);

  const plans = useMemo(() => mergePlans(apiPlans), [apiPlans]);
  const hasActivePro = !!(status?.pro && !status?.owner);
  const isLifetime = hasActivePro && !status?.planExpiresAt;
  const activeCode = status?.activePlanCode || status?.preferredPlan || null;
  const awaitingApproval = !!(
    status?.pendingPayment &&
    (status.pendingPayment.utr ||
      String(status.pendingPayment.status || "").toUpperCase() === "UPI_SUBMITTED")
  );
  const pendingPlanCode = status?.pendingPayment?.planCode || null;

  const currentPlan = useMemo(() => {
    if (!hasActivePro) return null;
    if (isLifetime) {
      return plans.find((p) => p.code === "COMPANY_PACK_LIFETIME") || null;
    }
    if (activeCode && activeCode !== "FREE" && activeCode !== "VIDEO_PACK_5") {
      return plans.find((p) => p.code === activeCode) || null;
    }
    return plans.find((p) => p.code === "PRO_MONTHLY") || null;
  }, [hasActivePro, isLifetime, activeCode, plans]);

  const pendingPlan = useMemo(() => {
    if (!awaitingApproval || !pendingPlanCode) return null;
    return plans.find((p) => p.code === pendingPlanCode) || null;
  }, [awaitingApproval, pendingPlanCode, plans]);

  const videoPlan = plans.find((p) => p.code === "VIDEO_PACK_5");
  // Wait until billing status is loaded — avoid flashing the full catalog
  const showCatalog = statusReady && !hasActivePro && !status?.owner && !awaitingApproval;

  const corePlans = plans.filter((p) => p.code === "PRO_MONTHLY" || p.code === "PRO_YEARLY");
  const lifetimePlan = plans.find((p) => p.code === "COMPANY_PACK_LIFETIME");

  const load = async () => {
    try {
      const [p, s] = await Promise.all([fetchPlans(), fetchBillingStatus()]);
      setApiPlans(p.plans || []);
      setFreeLimits(p.freeLimits || null);
      setStatus(s);
      if (user) {
        localStorage.setItem(
          "user",
          JSON.stringify({
            ...user,
            plan: s.plan,
            pro: s.pro,
            owner: s.owner,
            planStatus: s,
            features: s.features,
            preferredPlan: s.preferredPlan || user.preferredPlan,
            paymentSetupRequired: !!s.paymentSetupRequired,
          })
        );
        window.dispatchEvent(
          new CustomEvent("profile-updated", {
            detail: {
              ...user,
              plan: s.plan,
              pro: s.pro,
              owner: s.owner,
              features: s.features,
              paymentSetupRequired: !!s.paymentSetupRequired,
            },
          })
        );
      }
    } catch (e) {
      setError(e.response?.data?.message || e.message || "Could not load pricing");
      setApiPlans([]);
    } finally {
      setStatusReady(true);
    }
  };

  useEffect(() => {
    load();
  }, []);

  // If a UTR was already submitted, never keep the QR modal open
  useEffect(() => {
    if (status?.pendingPayment?.utr && upiCheckout) {
      setUpiCheckout(null);
    }
  }, [status?.pendingPayment, upiCheckout]);

  const clearCheckoutQuery = () => {
    // Keep fromSignup so payment-only mode / route guard stay stable while QR is open
    if (!searchParams.get("checkout")) return;
    const next = new URLSearchParams(searchParams);
    next.delete("checkout");
    if (!signupFlow) next.delete("fromSignup");
    setSearchParams(next, { replace: true });
  };

  useEffect(() => {
    const checkout =
      searchParams.get("checkout") ||
      (signupFlow ? user?.preferredPlan || user?.planStatus?.preferredPlan || "" : "");
    if (!checkout || paymentStartRef.current || upiCheckout || pendingResult) return;

    // Only skip when UTR already submitted (awaiting owner)
    const submitted =
      status?.pendingPayment &&
      (status.pendingPayment.utr ||
        String(status.pendingPayment.status || "").toUpperCase() === "UPI_SUBMITTED");
    if (submitted) {
      paymentStartRef.current = true;
      setCheckoutHandled(true);
      return;
    }

    // Wait for billing status on normal pricing page; signup can start immediately
    if (!signupFlow && !status) return;
    if (status?.pro || status?.owner) return;

    paymentStartRef.current = true;
    setCheckoutHandled(true);
    pay(checkout).finally(() => {
      if (!signupFlow) clearCheckoutQuery();
      else {
        const next = new URLSearchParams(searchParams);
        next.delete("checkout");
        next.set("fromSignup", "1");
        setSearchParams(next, { replace: true });
      }
    });
  }, [status, searchParams, signupFlow, upiCheckout, pendingResult]);

  const pay = async (planCode) => {
    setError("");
    setMessage("");
    setLoading(planCode);
    setUtr("");
    try {
      const result = await startUpiPayment(planCode);
      if (result.alreadyPro) {
        setMessage(result.message);
        await load();
        navigate("/dashboard");
        return;
      }
      setUpiCheckout(result);
    } catch (e) {
      paymentStartRef.current = false;
      setCheckoutHandled(false);
      setError(e.response?.data?.message || e.message || "Could not start UPI payment");
    } finally {
      setLoading("");
    }
  };

  const submitUtr = async () => {
    if (!upiCheckout?.paymentRef) return;
    setSubmittingUtr(true);
    setError("");
    try {
      const result = await submitUpiUtr(upiCheckout.paymentRef, utr);
      setPendingResult(result);
      setUpiCheckout(null);
      setUtr("");
      setCheckoutHandled(true);
      clearCheckoutQuery();
      if (!signupFlow) {
        await load();
      }
    } catch (e) {
      setError(e.response?.data?.message || e.message || "Could not submit UTR");
    } finally {
      setSubmittingUtr(false);
    }
  };

  const goToLoginAfterSignupPayment = () => {
    localStorage.clear();
    sessionStorage.clear();
    setPendingResult(null);
    setUpiCheckout(null);
    navigate("/login", {
      replace: true,
      state: {
        notice:
          "Payment submitted for review. Sign in with your email/username and password. You can use Free limits until Pro is approved.",
      },
    });
  };

  const isDisabled = (plan) => {
    if (!plan || loading || status?.owner) return true;
    if (plan.code === "VIDEO_PACK_5") return false;
    if (hasActivePro) return true;
    return false;
  };

  const buttonLabel = (plan) => {
    if (loading === plan.code) return "Preparing QR...";
    if (status?.owner) return "Already free Pro";
    if (hasActivePro && plan.code !== "VIDEO_PACK_5") return "Current plan";
    return `Pay ${plan.displayAmount} via UPI`;
  };

  const content = (
    <>
      {signupFlow ? (
        !upiCheckout && !pendingResult ? (
        <div className="pricing-signup-card">
          <span className="pricing-badge">
            <Crown size={14} /> Complete payment
          </span>
          <h1>Pay to finish creating your account</h1>
          <p>
            Scan the UPI QR and submit your transaction ID. You cannot use the site until this
            step is done. After that, sign in — Free limits apply until Pro is approved.
          </p>
          {error && (
            <div className="pricing-error" style={{ marginTop: "1rem", textAlign: "center" }}>
              <p>{error}</p>
              <button
                type="button"
                className="pricing-btn"
                style={{ marginTop: "0.75rem", width: "auto", display: "inline-flex" }}
                onClick={() => {
                  setError("");
                  paymentStartRef.current = false;
                  setCheckoutHandled(false);
                }}
              >
                Try again
              </button>
            </div>
          )}
          {!error && (
            <p className="dashboard-panel-empty" style={{ marginTop: "1.25rem" }}>
              {loading ? "Preparing QR…" : "Opening payment…"}
            </p>
          )}
        </div>
        ) : null
      ) : (
      <div className="pricing-page">
        <div className="pricing-hero">
          <span className="pricing-badge">
            <Crown size={14} /> Plans &amp; access
          </span>
          <h1>
            {hasActivePro
              ? "Your current plan"
              : awaitingApproval
                ? "Payment awaiting approval"
                : "Upgrade when you need more practice"}
          </h1>
          <p>
            {hasActivePro
              ? "You only see your current plan here. Other plans appear again after it expires."
              : awaitingApproval
                ? "Other plans are hidden until this payment is approved or rejected. You can keep using Free limits until then."
                : "Pay the exact amount via GPay / UPI QR. After you submit your UTR, Pro unlocks only when the owner approves — you can leave this page anytime."}
          </p>
          <div className="pricing-hero-stack">
            {status?.referralDiscountActive && (
              <div className="pricing-referral-note">
                Referral discount active — <strong>15% off</strong> all plans on your next checkout.
              </div>
            )}
            {status?.owner && (
              <div className="pricing-owner-note">
                Owner account — Career Pro is free forever. No payment needed.
              </div>
            )}
            {status && !status.owner && (
              <div className={`pricing-plan-chip ${status.pro ? "pro" : "free"}`}>
                Current:{" "}
                <strong>
                  {status.pro ? planLabel(activeCode) : "Free"}
                </strong>
                {status.pro && status.planExpiresAt && (
                  <> · expires {new Date(status.planExpiresAt).toLocaleDateString()}</>
                )}
                {status.pro && !status.planExpiresAt && <> · lifetime</>}
              </div>
            )}
            {status?.pendingPayment && !status.pro && (
              <div className="pricing-pending-note">
                Payment pending approval for{" "}
                <strong>
                  {planLabel(status.pendingPayment.planCode)}
                  {status.pendingPayment.displayAmount
                    ? ` (${status.pendingPayment.displayAmount})`
                    : ""}
                </strong>
                . Other plans stay hidden until this is approved or rejected. Free limits still work.
              </div>
            )}
          </div>
        </div>

        {!statusReady && (
          <p className="dashboard-panel-empty" style={{ marginTop: "1.5rem" }}>
            Loading your plan…
          </p>
        )}

        {statusReady && awaitingApproval && !hasActivePro && (
          <section className="pricing-section">
            <div className="pricing-section-head">
              <h2>Pending plan</h2>
              <p>Waiting for owner approval. You cannot switch plans until then.</p>
            </div>
            <div className="pricing-grid pricing-grid-core pricing-grid-single">
              <article className="pricing-card featured">
                <div className="pricing-tag">Awaiting approval</div>
                <div className="pricing-card-top">
                  <span className="pricing-tier">Pending</span>
                  <h3>
                    {pendingPlan?.name?.replace(" — ", " ") ||
                      planLabel(pendingPlanCode)}
                  </h3>
                  <p className="pricing-price">
                    {status.pendingPayment.displayAmount ||
                      pendingPlan?.displayAmount ||
                      "—"}
                    <span>
                      {pendingPlanCode?.includes("YEAR")
                        ? "/year"
                        : pendingPlanCode?.includes("LIFETIME")
                          ? " one-time"
                          : pendingPlanCode?.includes("VIDEO")
                            ? " one-time"
                            : "/month"}
                    </span>
                  </p>
                  <p className="pricing-desc">
                    {pendingPlan?.description ||
                      "Submitted for review. Pro unlocks only after approval."}
                  </p>
                </div>
                {status.pendingPayment.utr && (
                  <ul>
                    <li>
                      <Check size={16} /> UTR submitted:{" "}
                      <code>{status.pendingPayment.utr}</code>
                    </li>
                    <li>
                      <Check size={16} /> Free limits available until approval
                    </li>
                    <li className="muted">Other plans unlock after approve / reject</li>
                  </ul>
                )}
                <button type="button" className="pricing-btn" disabled>
                  Waiting for approval
                </button>
              </article>
            </div>
          </section>
        )}

        {statusReady && hasActivePro && (
          <section className="pricing-section">
            <div className="pricing-section-head">
              <h2>Current plan</h2>
              <p>Your active subscription. Other plans unlock after this one ends.</p>
            </div>
            <div className="pricing-grid pricing-grid-core pricing-grid-single">
              {currentPlan && (
                <article className="pricing-card featured">
                  <div className="pricing-tag">Active</div>
                  <div className="pricing-card-top">
                    <span className="pricing-tier">Pro</span>
                    <h3>{currentPlan.name.replace(" — ", " ")}</h3>
                    <p className="pricing-price">
                      {currentPlan.displayAmount}
                      <span>
                        {currentPlan.code.includes("YEAR")
                          ? "/year"
                          : currentPlan.code.includes("LIFETIME")
                            ? " one-time"
                            : "/month"}
                      </span>
                    </p>
                    <p className="pricing-desc">{currentPlan.description}</p>
                  </div>
                  <ul>
                    {(currentPlan.features || []).map((f) => (
                      <li key={f}>
                        <Check size={16} /> {f}
                      </li>
                    ))}
                  </ul>
                  <button type="button" className="pricing-btn" disabled>
                    Current plan
                  </button>
                </article>
              )}
            </div>
          </section>
        )}

        {showCatalog && (
          <>
            <section className="pricing-section">
              <div className="pricing-section-head">
                <h2>Core plans</h2>
                <p>Choose free, monthly, or yearly access.</p>
              </div>
              <div className="pricing-grid pricing-grid-core">
                <article className="pricing-card">
                  <div className="pricing-card-top">
                    <span className="pricing-tier">Starter</span>
                    <h3>Free</h3>
                    <p className="pricing-price">
                      ₹0<span>/month</span>
                    </p>
                    <p className="pricing-desc">Try core tools with monthly allowances.</p>
                  </div>
                  <ul>
                    <li>
                      <Check size={16} /> {freeLimits?.textInterviewsPerMonth ?? 2} text practices /
                      month · max {freeLimits?.textMaxQuestions ?? 3} questions each
                    </li>
                    <li>
                      <Check size={16} /> {freeLimits?.codingSessionsPerMonth ?? 1} coding round /
                      month · max {freeLimits?.codingMaxQuestions ?? 2} questions
                    </li>
                    <li>
                      <Check size={16} /> Service companies only (TCS, Infosys, Wipro…) — top-tier needs Pro
                    </li>
                    <li>
                      <Check size={16} /> {freeLimits?.resumeScansPerMonth ?? 1} resume AI scan /
                      month (analyze only)
                    </li>
                    <li>
                      <Check size={16} /> Dashboard &amp; interview history
                    </li>
                    <li className="muted">Resume interview questions — Career Pro</li>
                    <li className="muted">Top-tier companies (Google, Amazon, Meta…) — Career Pro</li>
                    <li className="muted">Live video — Video Pack or Pro</li>
                  </ul>
                  <button
                    type="button"
                    className="pricing-btn ghost"
                    onClick={() => navigate("/dashboard")}
                  >
                    Continue free
                  </button>
                </article>

                {corePlans.map((plan) => {
                  const featured = plan.code === "PRO_YEARLY";
                  return (
                    <article
                      key={plan.code}
                      className={`pricing-card${featured ? " featured" : ""}`}
                    >
                      {featured && <div className="pricing-tag">Best value</div>}
                      <div className="pricing-card-top">
                        <span className="pricing-tier">Pro</span>
                        <h3>{plan.name.replace(" — ", " ")}</h3>
                        <p className="pricing-price">
                          {plan.displayAmount}
                          <span>{plan.code.includes("YEAR") ? "/year" : "/month"}</span>
                        </p>
                        <p className="pricing-desc">{plan.description}</p>
                      </div>
                      <ul>
                        {(plan.features || []).map((f) => (
                          <li key={f}>
                            <Check size={16} /> {f}
                          </li>
                        ))}
                      </ul>
                      <button
                        type="button"
                        className="pricing-btn"
                        disabled={isDisabled(plan)}
                        onClick={() => pay(plan.code)}
                      >
                        {buttonLabel(plan)}
                      </button>
                    </article>
                  );
                })}
              </div>
            </section>

            <section className="pricing-section">
              <div className="pricing-section-head">
                <h2>Add-ons &amp; lifetime</h2>
                <p>Buy video credits, or unlock lifetime Career Pro.</p>
              </div>
              <div className="pricing-grid pricing-grid-addons">
                {videoPlan && (
                  <article className="pricing-card addon">
                    <div className="pricing-card-icon video">
                      <Video size={22} />
                    </div>
                    <div className="pricing-card-top">
                      <span className="pricing-tier">Add-on</span>
                      <h3>{videoPlan.name}</h3>
                      <p className="pricing-price">
                        {videoPlan.displayAmount}
                        <span> one-time</span>
                      </p>
                      <p className="pricing-desc">{videoPlan.description}</p>
                    </div>
                    <ul>
                      {(videoPlan.features || []).map((f) => (
                        <li key={f}>
                          <Check size={16} /> {f}
                        </li>
                      ))}
                    </ul>
                    <button
                      type="button"
                      className="pricing-btn"
                      disabled={isDisabled(videoPlan)}
                      onClick={() => pay(videoPlan.code)}
                    >
                      {buttonLabel(videoPlan)}
                    </button>
                  </article>
                )}

                {lifetimePlan && (
                  <article className="pricing-card lifetime highlight">
                    <div className="pricing-tag lifetime-tag">
                      <InfinityIcon size={12} /> Most complete
                    </div>
                    <div className="pricing-card-icon lifetime">
                      <Briefcase size={22} />
                    </div>
                    <div className="pricing-card-top">
                      <span className="pricing-tier">Lifetime</span>
                      <h3>Company Pack Lifetime</h3>
                      <p className="pricing-price">
                        {lifetimePlan.displayAmount || LIFETIME_DISPLAY}
                        <span> one-time</span>
                      </p>
                      <p className="pricing-desc">
                        {lifetimePlan.description || "Pay once — full Career Pro forever."}
                      </p>
                    </div>
                    <ul>
                      {(lifetimePlan.features || []).map((f) => (
                        <li key={f}>
                          <Check size={16} /> {f}
                        </li>
                      ))}
                    </ul>
                    <button
                      type="button"
                      className="pricing-btn gold"
                      disabled={isDisabled(lifetimePlan)}
                      onClick={() => pay(lifetimePlan.code)}
                    >
                      {buttonLabel(lifetimePlan)}
                    </button>
                  </article>
                )}
              </div>
            </section>
          </>
        )}

        {status?.owner && (
          <div className="pricing-owner-note" style={{ marginTop: "1rem" }}>
            Owner accounts do not need to purchase plans.
          </div>
        )}

        {message && <div className="pricing-success">{message}</div>}
        {error && <div className="pricing-error">{error}</div>}

        <div className="pricing-extra">
          <Zap size={18} />
          <div>
            <strong>How UPI payment works</strong>
            <p>
              Scan the QR and pay the exact amount. Submit your UTR. You can leave anytime —
              access unlocks only after owner approval (usually within a few hours).
            </p>
          </div>
          <Sparkles size={18} />
        </div>
      </div>
      )}

      {upiCheckout && (
        <div
          className={signupFlow ? "upi-signup-panel" : "upi-modal-backdrop"}
          role="dialog"
          aria-modal="true"
        >
          <div className={signupFlow ? "upi-signup-box" : "upi-modal"}>
            {!signupFlow && (
              <button
                type="button"
                className="upi-modal-close"
                onClick={() => setUpiCheckout(null)}
                aria-label="Close"
              >
                <X size={18} />
              </button>
            )}
            <h2>Pay exactly {upiCheckout.displayAmount}</h2>
            <p className="upi-modal-sub">
              Scan with GPay / PhonePe / Paytm. Amount must be{" "}
              <strong>{upiCheckout.displayAmount}</strong> — not more, not less.
            </p>
            <img
              className="upi-qr"
              src={upiCheckout.qrUrl}
              alt={`UPI QR for ${upiCheckout.displayAmount}`}
            />
            <p className="upi-plan-line">
              {upiCheckout.planName} · Ref <code>{upiCheckout.paymentRef}</code>
            </p>
            <a className="pricing-btn" href={upiCheckout.upiDeepLink}>
              Open UPI app
            </a>
            <label className="upi-utr-label" htmlFor="utr">
              After payment, paste UTR / Transaction ID
            </label>
            <input
              id="utr"
              className="upi-utr-input"
              value={utr}
              onChange={(e) => setUtr(e.target.value)}
              placeholder="e.g. 123456789012"
              autoComplete="off"
            />
            <button
              type="button"
              className="pricing-btn gold"
              disabled={submittingUtr || utr.trim().length < 6}
              onClick={submitUtr}
            >
              {submittingUtr ? "Submitting..." : "I have submitted transaction ID"}
            </button>
            <p className="upi-help">
              {signupFlow
                ? "After you submit, you will confirm by email (optional) and return to login. Free limits stay available until Pro is approved."
                : "After submit, you can leave this page. Pro stays locked until the payment is approved."}
            </p>
          </div>
        </div>
      )}

      {pendingResult && (
        <div
          className={signupFlow ? "upi-signup-panel" : "upi-modal-backdrop"}
          role="dialog"
          aria-modal="true"
        >
          <div className={signupFlow ? "upi-signup-box" : "upi-modal"}>
            {!signupFlow && (
              <button
                type="button"
                className="upi-modal-close"
                onClick={() => setPendingResult(null)}
                aria-label="Close"
              >
                <X size={18} />
              </button>
            )}
            <h2>{pendingResult.title || "Payment submitted for review"}</h2>
            <p className="upi-modal-sub">
              {signupFlow
                ? "Thanks! Your payment details were sent for review. Sign in next — you can use Free limits until the owner approves Pro."
                : pendingResult.message}
            </p>
            {!signupFlow && <p className="upi-help">{pendingResult.reminder}</p>}
            <button
              type="button"
              className="pricing-btn ghost"
              onClick={() => {
                if (signupFlow) {
                  goToLoginAfterSignupPayment();
                  return;
                }
                setPendingResult(null);
                navigate("/dashboard");
              }}
            >
              {signupFlow ? "Back to login" : "Continue on Free until approved"}
            </button>
          </div>
        </div>
      )}
    </>
  );

  if (signupFlow) {
    return (
      <div className="pricing-signup-shell auth-force-light">
        <div className="pricing-signup-only">{content}</div>
      </div>
    );
  }

  return <AppLayout>{content}</AppLayout>;
}

export default Pricing;
