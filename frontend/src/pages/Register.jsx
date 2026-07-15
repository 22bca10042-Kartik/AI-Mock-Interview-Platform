import { useState, useEffect, useMemo, useRef } from "react";
import { signup, sendOtp, checkUsername, checkReferral, login } from "../services/authService";
import { saveUserProfile } from "../services/userService";
import { useNavigate, Link, useSearchParams } from "react-router-dom";
import { Sparkles, Mic, FileText, BarChart3, Mail, Check, Clock } from "lucide-react";
import { BRAND_NAME } from "../config/brand";
import { LIFETIME_AMOUNT, LIFETIME_PLAN_CODE } from "../config/plans";
import {
  validateSignupEmail,
  validatePassword,
  validateUsername,
  validatePhone,
} from "../utils/emailValidation";
import "../auth.css";

const RESEND_COOLDOWN = 60;
const OTP_WAIT_SECONDS = 120;
const REFERRAL_OFF = 0.15;

const SIGNUP_PLANS = [
  {
    id: "FREE",
    name: "Free Starter",
    amount: 0,
    period: "/month",
    blurb: "Limited questions · service companies · resume analyze only",
    perks: ["Dashboard & history", "Monthly quotas", "Upgrade anytime"],
  },
  {
    id: "PRO_MONTHLY",
    name: "Career Pro",
    amount: 699,
    period: "/month",
    blurb: "Unlimited interviews, video, coding & resume AI",
    perks: ["Unlimited practice", "Live video included", "Priority coaching"],
    featured: true,
  },
  {
    id: "PRO_YEARLY",
    name: "Career Pro Yearly",
    amount: 4999,
    period: "/year",
    blurb: "Full Pro for 12 months — placement season ready",
    perks: ["Everything in Monthly", "Best yearly value", "12 months access"],
  },
  {
    id: LIFETIME_PLAN_CODE,
    name: "Lifetime Access",
    amount: LIFETIME_AMOUNT,
    period: "one-time",
    blurb: "Pay once — Career Pro forever",
    perks: ["Lifetime Pro", "No renewals", "All features forever"],
  },
];

const isPaidPlan = (planId) => planId && planId !== "FREE";

const FIELD_ORDER = [
  "name",
  "username",
  "phone",
  "email",
  "otp",
  "password",
  "confirmPassword",
  "referralCode",
  "selectedPlan",
];

const FIELD_LABELS = {
  name: "Full name",
  username: "Username",
  phone: "Phone number",
  email: "Email",
  otp: "Email OTP",
  password: "Password",
  confirmPassword: "Confirm password",
  referralCode: "Referral code",
  selectedPlan: "Plan selection",
};

function formatInr(amount) {
  return `₹${amount.toLocaleString("en-IN")}`;
}

function useForceAuthLight() {
  useEffect(() => {
    document.documentElement.classList.add("auth-force-light");
    document.documentElement.setAttribute("data-theme", "light");
    document.documentElement.style.colorScheme = "light";
    return () => {
      document.documentElement.classList.remove("auth-force-light");
      const stored = localStorage.getItem("interviewai-theme") || "light";
      const next = stored === "dark" ? "dark" : "light";
      document.documentElement.setAttribute("data-theme", next);
      document.documentElement.style.colorScheme = next;
    };
  }, []);
}

function Register() {
  useForceAuthLight();
  const navigate = useNavigate();
  const [searchParams] = useSearchParams();
  const refFromUrl = (searchParams.get("ref") || "").trim().toUpperCase();

  const [user, setUser] = useState({
    name: "",
    username: "",
    email: "",
    phone: "",
    password: "",
    otp: "",
    referralCode: refFromUrl,
    role: "STUDENT",
    selectedPlan: "FREE",
  });
  const [confirmPassword, setConfirmPassword] = useState("");
  const [errors, setErrors] = useState({});
  const [loading, setLoading] = useState(false);
  const [otpSent, setOtpSent] = useState(false);
  const [otpLoading, setOtpLoading] = useState(false);
  const [otpMessage, setOtpMessage] = useState("");
  const [resendCooldown, setResendCooldown] = useState(0);
  const [otpWaitLeft, setOtpWaitLeft] = useState(0);
  const [referralValid, setReferralValid] = useState(false);
  const [referralMsg, setReferralMsg] = useState("");
  const [referralChecking, setReferralChecking] = useState(!!refFromUrl);
  const formRef = useRef(null);

  const planPrices = useMemo(() => {
    return SIGNUP_PLANS.map((plan) => {
      if (!plan.amount) {
        return { ...plan, displayPrice: "₹0", strike: null };
      }
      if (referralValid) {
        const discounted = Math.round(plan.amount * (1 - REFERRAL_OFF));
        return {
          ...plan,
          displayPrice: formatInr(discounted),
          strike: formatInr(plan.amount),
        };
      }
      return { ...plan, displayPrice: formatInr(plan.amount), strike: null };
    });
  }, [referralValid]);

  useEffect(() => {
    if (resendCooldown <= 0) return;
    const timer = setTimeout(() => setResendCooldown((c) => c - 1), 1000);
    return () => clearTimeout(timer);
  }, [resendCooldown]);

  useEffect(() => {
    if (otpWaitLeft <= 0) return;
    const timer = setTimeout(() => setOtpWaitLeft((c) => c - 1), 1000);
    return () => clearTimeout(timer);
  }, [otpWaitLeft]);

  useEffect(() => {
    const u = user.username.trim();
    if (!u) {
      setErrors((prev) => ({ ...prev, username: undefined }));
      return;
    }
    const err = validateUsername(u);
    if (err) {
      setErrors((prev) => ({ ...prev, username: err }));
      return;
    }
    const t = setTimeout(async () => {
      try {
        const res = await checkUsername(u);
        if (!res.data.available) {
          setErrors((prev) => ({
            ...prev,
            username: res.data.message || "Username already exists",
          }));
        } else {
          setErrors((prev) => ({ ...prev, username: undefined }));
        }
      } catch {
        /* ignore network blips while typing */
      }
    }, 400);
    return () => clearTimeout(t);
  }, [user.username]);

  useEffect(() => {
    const code = user.referralCode.trim();
    if (!code) {
      setReferralValid(false);
      setReferralMsg("");
      setReferralChecking(false);
      return;
    }
    let cancelled = false;
    setReferralChecking(true);
    const t = setTimeout(async () => {
      try {
        const res = await checkReferral(code);
        if (cancelled) return;
        const valid = !!res.data?.valid;
        setReferralValid(valid);
        setReferralMsg(
          res.data?.message ||
            (valid ? "Referral code applied — 15% off all plans" : "Invalid referral code")
        );
      } catch (err) {
        if (cancelled) return;
        const status = err.response?.status;
        setReferralValid(false);
        setReferralMsg(
          status === 404
            ? "Referral check unavailable — restart the backend, then try again"
            : err.response?.data?.message || "Could not verify referral code"
        );
      } finally {
        if (!cancelled) setReferralChecking(false);
      }
    }, 350);
    return () => {
      cancelled = true;
      clearTimeout(t);
    };
  }, [user.referralCode]);

  const formatWait = (seconds) => {
    const m = Math.floor(seconds / 60);
    const s = seconds % 60;
    return `${m}:${String(s).padStart(2, "0")}`;
  };

  const handleChange = (e) => {
    const { name, value } = e.target;
    setUser({ ...user, [name]: value });
    if (name === "email") {
      setOtpSent(false);
      setOtpMessage("");
      setResendCooldown(0);
      setOtpWaitLeft(0);
    }
  };

  const handleSendOtp = async () => {
    setOtpMessage("");
    const emailError = validateSignupEmail(user.email);
    if (emailError) {
      setErrors({ email: emailError });
      scrollToField("email");
      return;
    }
    if (resendCooldown > 0) return;

    setOtpWaitLeft(OTP_WAIT_SECONDS);
    setOtpLoading(true);
    try {
      const res = await sendOtp(user.email.trim());
      const msg = res.data?.message || "OTP sent to your email";
      if (/could not be sent|failed/i.test(msg)) {
        setOtpWaitLeft(0);
        setErrors({ email: "OTP could not be sent. Please try again." });
        return;
      }
      setOtpSent(true);
      setOtpMessage(msg);
      setResendCooldown(RESEND_COOLDOWN);
    } catch (error) {
      setOtpWaitLeft(0);
      const data = error.response?.data;
      const msg =
        (typeof data === "object" && data?.message) ||
        (typeof data === "string" && data) ||
        "OTP could not be sent. Please try again.";
      setErrors({ email: msg.replace(/OTP:\s*\d+/gi, "").trim() || "OTP could not be sent. Please try again." });
    } finally {
      setOtpLoading(false);
    }
  };

  const scrollToField = (fieldKey) => {
    requestAnimationFrame(() => {
      const root = formRef.current;
      if (!root) return;
      const group = root.querySelector(`[data-field="${fieldKey}"]`);
      if (group) {
        group.scrollIntoView({ behavior: "smooth", block: "center" });
        group.classList.add("field-error-highlight");
        setTimeout(() => group.classList.remove("field-error-highlight"), 2200);
      }
      const focusable = root.querySelector(`#${fieldKey}`);
      if (focusable && typeof focusable.focus === "function") {
        setTimeout(() => focusable.focus({ preventScroll: true }), 300);
      }
    });
  };

  const collectValidationErrors = () => {
    const next = {};

    if (!user.name.trim()) {
      next.name = "Full name is required";
    }

    const usernameError = validateUsername(user.username);
    if (usernameError) next.username = usernameError;

    const phoneError = validatePhone(user.phone);
    if (phoneError) next.phone = phoneError;

    const emailError = validateSignupEmail(user.email);
    if (emailError) next.email = emailError;

    if (!otpSent) {
      next.email = next.email || "Send OTP to your email before creating account";
    } else if (!user.otp.trim()) {
      next.otp = "Enter the 6-digit OTP from your email";
    } else if (!/^\d{6}$/.test(user.otp.trim())) {
      next.otp = "OTP must be 6 digits";
    }

    const passwordError = validatePassword(user.password);
    if (passwordError) next.password = passwordError;

    if (!confirmPassword.trim()) {
      next.confirmPassword = "Confirm your password";
    } else if (user.password !== confirmPassword) {
      next.confirmPassword = "Passwords do not match";
    }

    if (user.referralCode.trim() && !referralValid && !referralChecking) {
      next.referralCode = "Enter a valid referral code or leave it blank";
    }

    if (!user.selectedPlan) {
      next.selectedPlan = "Please choose a plan";
    }

    return next;
  };

  const showValidationErrors = (next) => {
    setErrors(next);
    const first = FIELD_ORDER.find((key) => next[key]);
    if (first) scrollToField(first);
  };

  const handleSubmit = async (e) => {
    e.preventDefault();

    const validationErrors = collectValidationErrors();
    if (Object.keys(validationErrors).length > 0) {
      showValidationErrors(validationErrors);
      return;
    }

    setErrors({});
    setLoading(true);
    try {
      const payload = {
        name: user.name.trim(),
        username: user.username.trim().toLowerCase(),
        email: user.email.trim().toLowerCase(),
        phone: user.phone.trim(),
        password: user.password,
        otp: user.otp.trim(),
        role: user.role,
        selectedPlan: user.selectedPlan,
        referralCode: user.referralCode.trim() || undefined,
      };
      await signup(payload);

      const plan = user.selectedPlan;
      if (isPaidPlan(plan)) {
        // Payment during account creation: auto sign-in then open UPI checkout
        const loginRes = await login({
          email: payload.email,
          password: user.password,
        });
        const data = loginRes.data;
        if (data?.token && data?.user) {
          localStorage.setItem("token", data.token);
          saveUserProfile({
            ...data.user,
            paymentSetupRequired: true,
            preferredPlan: plan,
            planStatus: {
              ...(data.user.planStatus || {}),
              paymentSetupRequired: true,
              preferredPlan: plan,
            },
          });
          navigate(`/pricing?checkout=${encodeURIComponent(plan)}&fromSignup=1`);
          return;
        }
        navigate("/login?registered=1", {
          state: {
            notice: "Account created. Sign in, then open Plans & access to complete payment.",
          },
        });
        return;
      }
      navigate("/login?registered=1", {
        state: { notice: "Your account is created. Please sign in to continue." },
      });
    } catch (error) {
      const data = error.response?.data;
      if (typeof data === "object" && data !== null) {
        const next = data.message ? { general: data.message } : data;
        setErrors(next);
        const first = FIELD_ORDER.find((key) => next[key]);
        if (first) scrollToField(first);
      } else {
        setErrors({ general: data || "Registration failed" });
      }
    } finally {
      setLoading(false);
    }
  };

  const missingFields = FIELD_ORDER.filter((key) => errors[key]).map((key) => ({
    key,
    label: FIELD_LABELS[key],
    message: errors[key],
  }));

  const resendLabel = otpLoading
    ? "Sending..."
    : resendCooldown > 0
    ? `Resend (${resendCooldown}s)`
    : otpSent
    ? "Resend"
    : "Send OTP";

  return (
    <div className="auth-page auth-force-light">
      <div className="auth-branding">
        <div className="auth-branding-content">
          <div className="auth-logo">
            <div className="auth-logo-icon"><Sparkles size={22} /></div>
            <span>{BRAND_NAME} Pro</span>
          </div>
          <h2>Enterprise-grade interview prep</h2>
          <p>Choose your plan, practice with AI, and unlock video and coding when you upgrade.</p>
          <ul className="auth-features">
            <li><div className="auth-feature-icon"><Mic size={16} /></div>Role-specific AI mock interviews</li>
            <li><div className="auth-feature-icon"><FileText size={16} /></div>Resume AI + performance reports</li>
            <li><div className="auth-feature-icon"><BarChart3 size={16} /></div>Practice history &amp; scoring</li>
          </ul>
        </div>
      </div>

      <div className="auth-form-side">
        <div className="auth-card auth-card-wide">
          <h1>Create account</h1>
          <p className="auth-subtitle">
            Verify email, choose a plan, and complete UPI payment if you pick Pro
          </p>

          <form ref={formRef} onSubmit={handleSubmit} noValidate>
            {missingFields.length > 0 && (
              <div className="signup-missing-banner" role="alert" aria-live="polite">
                <strong>Please complete the following:</strong>
                <ul>
                  {missingFields.map((item) => (
                    <li key={item.key}>
                      <button
                        type="button"
                        className="signup-missing-link"
                        onClick={() => scrollToField(item.key)}
                      >
                        {item.label}: {item.message}
                      </button>
                    </li>
                  ))}
                </ul>
              </div>
            )}

            <div className={`form-group${errors.name ? " has-error" : ""}`} data-field="name">
              <label className="form-label" htmlFor="name">Full name</label>
              <input id="name" name="name" placeholder="Rahul Sharma" value={user.name}
                onChange={(e) => {
                  handleChange(e);
                  if (errors.name) setErrors((prev) => ({ ...prev, name: undefined }));
                }}
                autoComplete="name" />
              {errors.name && <p className="error">{errors.name}</p>}
            </div>

            <div className={`form-group${errors.username ? " has-error" : ""}`} data-field="username">
              <label className="form-label" htmlFor="username">Username</label>
              <input id="username" name="username" placeholder="rahul_sharma"
                value={user.username} onChange={handleChange} autoComplete="username" />
              {errors.username && <p className="error">{errors.username}</p>}
            </div>

            <div className={`form-group${errors.phone ? " has-error" : ""}`} data-field="phone">
              <label className="form-label" htmlFor="phone">Phone number</label>
              <input id="phone" name="phone" type="tel" placeholder="+1 555 123 4567"
                value={user.phone} onChange={handleChange} autoComplete="tel" />
              <p className="form-hint">Include country code (works for any country).</p>
              {errors.phone && <p className="error">{errors.phone}</p>}
            </div>

            <div className={`form-group${errors.email ? " has-error" : ""}`} data-field="email">
              <label className="form-label" htmlFor="email">Email</label>
              <div className="otp-email-row">
                <input id="email" type="email" name="email" placeholder="you@example.com"
                  value={user.email}
                  onChange={(e) => {
                    handleChange(e);
                    if (errors.email) setErrors((prev) => ({ ...prev, email: undefined }));
                    setOtpMessage("");
                    setOtpWaitLeft(0);
                  }}
                  />
                <button type="button" className="otp-send-btn" onClick={handleSendOtp}
                  disabled={otpLoading || !user.email.trim() || resendCooldown > 0}>
                  <Mail size={16} />
                  {resendLabel}
                </button>
              </div>
              {errors.email && <p className="error">{errors.email}</p>}
              {otpMessage && <p className="otp-success">{otpMessage}</p>}
              {otpWaitLeft > 0 && (
                <div className="otp-wait-timer" role="status" aria-live="polite">
                  <div className="otp-wait-top">
                    <Clock size={15} />
                    <span>
                      OTP usually arrives within <strong>{formatWait(otpWaitLeft)}</strong> (2 minutes)
                    </span>
                  </div>
                  <div className="otp-wait-track" aria-hidden="true">
                    <div className="otp-wait-fill" style={{ width: `${(otpWaitLeft / OTP_WAIT_SECONDS) * 100}%` }} />
                  </div>
                  <p className="otp-wait-hint">Check your inbox and spam folder</p>
                </div>
              )}
            </div>

            <div
              className={`form-group${errors.otp ? " has-error" : ""}`}
              data-field="otp"
              style={!otpSent && !errors.otp ? { display: "none" } : undefined}
            >
              <label className="form-label" htmlFor="otp">Email OTP</label>
              <input id="otp" name="otp" placeholder="Enter 6-digit code from your email"
                value={user.otp} onChange={(e) => {
                  handleChange(e);
                  if (errors.otp) setErrors((prev) => ({ ...prev, otp: undefined }));
                }}
                maxLength={6} inputMode="numeric" />
              {errors.otp && <p className="error">{errors.otp}</p>}
              {!otpSent && errors.otp && (
                <p className="form-hint">Tap Send OTP on your email field above first.</p>
              )}
            </div>

            <div className={`form-group${errors.password ? " has-error" : ""}`} data-field="password">
              <label className="form-label" htmlFor="password">Password</label>
              <input id="password" type="password" name="password"
                placeholder="8+ chars, upper, lower, number, symbol"
                value={user.password} onChange={handleChange} minLength={8} autoComplete="new-password" />
              <p className="form-hint">Must include uppercase, lowercase, number, and special character.</p>
              {errors.password && <p className="error">{errors.password}</p>}
            </div>

            <div className={`form-group${errors.confirmPassword ? " has-error" : ""}`} data-field="confirmPassword">
              <label className="form-label" htmlFor="confirmPassword">Confirm password</label>
              <input id="confirmPassword" type="password" name="confirmPassword"
                placeholder="Re-enter your password"
                value={confirmPassword}
                onChange={(e) => {
                  setConfirmPassword(e.target.value);
                  if (errors.confirmPassword) setErrors((prev) => ({ ...prev, confirmPassword: undefined }));
                }}
                minLength={8} autoComplete="new-password" />
              {errors.confirmPassword && <p className="error">{errors.confirmPassword}</p>}
            </div>

            <div className={`form-group${errors.referralCode ? " has-error" : ""}`} data-field="referralCode">
              <label className="form-label" htmlFor="referralCode">Referral code (optional)</label>
              <input
                id="referralCode"
                name="referralCode"
                placeholder="Friend's code for 15% off"
                value={user.referralCode}
                onChange={(e) => {
                  handleChange({
                    target: {
                      name: "referralCode",
                      value: e.target.value.toUpperCase(),
                    },
                  });
                  if (errors.referralCode) {
                    setErrors((prev) => ({ ...prev, referralCode: undefined }));
                  }
                }}
                autoComplete="off"
              />
              {referralChecking && <p className="form-hint">Checking referral code…</p>}
              {!referralChecking && referralValid && (
                <div className="signup-referral-banner" role="status">
                  Referral discount active — <strong>15% off</strong> all paid plans
                </div>
              )}
              {!referralChecking && referralMsg && !referralValid && user.referralCode.trim() && (
                <p className="error">{referralMsg}</p>
              )}
              {errors.referralCode && <p className="error">{errors.referralCode}</p>}
              {!user.referralCode.trim() && (
                <p className="form-hint">
                  If a friend shared InterviewAI with you, enter their code for 15% off all plans.
                </p>
              )}
            </div>

            <div
              className={`form-group signup-plans-block${errors.selectedPlan ? " has-error" : ""}`}
              data-field="selectedPlan"
            >
                <label className="form-label">Choose your plan</label>
                <p className="signup-plans-intro">
                  {referralValid
                    ? "Prices below include your 15% referral discount. Paid plans show a UPI QR after signup — then you sign in."
                    : "Pick a starting plan. Paid plans show a UPI QR after signup — then you return to login."}
                </p>
                <div className="signup-plan-grid">
                  {planPrices.map((plan) => {
                    const selected = user.selectedPlan === plan.id;
                    return (
                      <button
                        key={plan.id}
                        type="button"
                        className={`signup-plan-card${selected ? " selected" : ""}${plan.featured ? " featured" : ""}`}
                        onClick={() => {
                          setUser({ ...user, selectedPlan: plan.id });
                          if (errors.selectedPlan) {
                            setErrors((prev) => ({ ...prev, selectedPlan: undefined }));
                          }
                        }}
                        aria-pressed={selected}
                      >
                        <span className="signup-plan-radio" aria-hidden="true">
                          {selected ? <Check size={12} strokeWidth={3} /> : null}
                        </span>
                        <span className="signup-plan-body">
                          <span className="signup-plan-top">
                            <span className="signup-plan-name">{plan.name}</span>
                            {plan.featured && <span className="signup-plan-tag">Recommended</span>}
                          </span>
                          <span className="signup-plan-price-row">
                            <span className="signup-plan-price">{plan.displayPrice}</span>
                            {plan.strike && (
                              <span className="signup-plan-strike">{plan.strike}</span>
                            )}
                            <span className="signup-plan-period">{plan.period}</span>
                          </span>
                          <span className="signup-plan-blurb">{plan.blurb}</span>
                        </span>
                      </button>
                    );
                  })}
                </div>
                {errors.selectedPlan && <p className="error">{errors.selectedPlan}</p>}
                <p className="signup-plan-note">
                  {isPaidPlan(user.selectedPlan)
                    ? "After you submit your transaction ID you’ll get email confirmation and return to login. Use Free limits until Pro is approved."
                    : "You can upgrade anytime from Plans & access after signing in."}
                </p>
              </div>

            <button type="submit" className="auth-submit-btn" disabled={loading}>
              {loading
                ? isPaidPlan(user.selectedPlan)
                  ? "Creating & opening payment..."
                  : "Creating account..."
                : isPaidPlan(user.selectedPlan)
                  ? "Create account & pay"
                  : "Create account"}
            </button>
            {errors.general && <div className="auth-general-error">{errors.general}</div>}
          </form>

          <div className="auth-link">
            Already have an account? <Link to="/login"> Sign in</Link>
          </div>
        </div>
      </div>
    </div>
  );
}

export default Register;
