import { useState, useEffect } from "react";
import { Link, useNavigate } from "react-router-dom";
import { Sparkles, Mic, FileText, BarChart3, Mail, Clock } from "lucide-react";
import { BRAND_NAME, BRAND_TAGLINE } from "../config/brand";
import { sendForgotPasswordOtp, resetPassword } from "../services/authService";
import { validateSignupEmail, validatePassword } from "../utils/emailValidation";
import "../auth.css";

const RESEND_COOLDOWN = 60;
const OTP_WAIT_SECONDS = 120;

function ForgotPassword() {
  const navigate = useNavigate();
  const [email, setEmail] = useState("");
  const [otp, setOtp] = useState("");
  const [newPassword, setNewPassword] = useState("");
  const [confirmPassword, setConfirmPassword] = useState("");
  const [otpSent, setOtpSent] = useState(false);
  const [otpLoading, setOtpLoading] = useState(false);
  const [otpMessage, setOtpMessage] = useState("");
  const [resendCooldown, setResendCooldown] = useState(0);
  const [otpWaitLeft, setOtpWaitLeft] = useState(0);
  const [loading, setLoading] = useState(false);
  const [errors, setErrors] = useState({});
  const [success, setSuccess] = useState("");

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

  useEffect(() => {
    if (resendCooldown <= 0) return;
    const t = setTimeout(() => setResendCooldown((c) => c - 1), 1000);
    return () => clearTimeout(t);
  }, [resendCooldown]);

  useEffect(() => {
    if (otpWaitLeft <= 0) return;
    const t = setTimeout(() => setOtpWaitLeft((c) => c - 1), 1000);
    return () => clearTimeout(t);
  }, [otpWaitLeft]);

  const formatWait = (seconds) => {
    const m = Math.floor(seconds / 60);
    const s = seconds % 60;
    return `${m}:${String(s).padStart(2, "0")}`;
  };

  const handleSendOtp = async () => {
    setErrors({});
    setOtpMessage("");
    setSuccess("");
    const emailError = validateSignupEmail(email);
    if (emailError) {
      setErrors({ email: emailError });
      return;
    }
    if (resendCooldown > 0) return;

    setOtpWaitLeft(OTP_WAIT_SECONDS);
    setOtpLoading(true);
    try {
      const res = await sendForgotPasswordOtp(email.trim().toLowerCase());
      const msg = res.data?.message || "OTP sent to your email";
      if (/could not be sent|failed|does not exist/i.test(msg) && /does not exist/i.test(msg)) {
        setOtpWaitLeft(0);
        setErrors({ email: "Email does not exist" });
        return;
      }
      if (/could not be sent|failed/i.test(msg) && !/sent to your email/i.test(msg)) {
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
      setErrors({
        email: /does not exist|not found/i.test(msg) ? "Email does not exist" : msg,
      });
    } finally {
      setOtpLoading(false);
    }
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    setErrors({});
    setSuccess("");

    const emailError = validateSignupEmail(email);
    const passwordError = validatePassword(newPassword);
    if (emailError || passwordError) {
      setErrors({ email: emailError || undefined, newPassword: passwordError || undefined });
      return;
    }
    if (!otpSent) {
      setErrors({ otp: "Send and enter the OTP first" });
      return;
    }
    if (!otp.trim()) {
      setErrors({ otp: "OTP is required" });
      return;
    }
    if (newPassword !== confirmPassword) {
      setErrors({ confirmPassword: "Passwords do not match" });
      return;
    }

    setLoading(true);
    try {
      const res = await resetPassword({
        email: email.trim().toLowerCase(),
        otp: otp.trim(),
        newPassword,
      });
      const msg =
        (typeof res.data === "object" && res.data.message) ||
        (typeof res.data === "string" && res.data) ||
        "Password updated. Please sign in.";
      setSuccess(msg);
      setTimeout(() => navigate("/login", { state: { notice: msg } }), 1200);
    } catch (error) {
      const data = error.response?.data;
      const msg =
        (typeof data === "object" && (data.message || data.general)) ||
        (typeof data === "string" && data) ||
        "Could not reset password";
      setErrors({ general: msg });
    } finally {
      setLoading(false);
    }
  };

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
            <span>{BRAND_NAME}</span>
          </div>
          <h2>{BRAND_TAGLINE}</h2>
          <p>Reset your password securely with an email OTP.</p>
          <ul className="auth-features">
            <li><div className="auth-feature-icon"><Mic size={16} /></div>AI-powered mock interviews</li>
            <li><div className="auth-feature-icon"><FileText size={16} /></div>Resume AI feedback</li>
            <li><div className="auth-feature-icon"><BarChart3 size={16} /></div>Practice history &amp; scoring</li>
          </ul>
        </div>
      </div>

      <div className="auth-form-side">
        <div className="auth-card">
          <h1>Forgot password</h1>
          <p className="auth-subtitle">We&apos;ll email you a code to set a new password</p>

          {success && <div className="auth-notice">{success}</div>}

          <form onSubmit={handleSubmit}>
            <div className="form-group">
              <label className="form-label" htmlFor="email">Email</label>
              <div className="otp-email-row">
                <input
                  id="email"
                  type="email"
                  value={email}
                  onChange={(e) => {
                    setEmail(e.target.value);
                    setOtpSent(false);
                    setOtpMessage("");
                    setResendCooldown(0);
                    setOtpWaitLeft(0);
                    if (errors.email) setErrors((prev) => ({ ...prev, email: undefined }));
                  }}
                  placeholder="you@example.com"
                  required
                  autoComplete="email"
                />
                <button
                  type="button"
                  className="otp-send-btn"
                  onClick={handleSendOtp}
                  disabled={otpLoading || !email.trim() || resendCooldown > 0}
                >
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
                    <div
                      className="otp-wait-fill"
                      style={{ width: `${(otpWaitLeft / OTP_WAIT_SECONDS) * 100}%` }}
                    />
                  </div>
                  <p className="otp-wait-hint">Check your inbox and spam folder</p>
                </div>
              )}
            </div>

            {otpSent && (
              <>
                <div className="form-group">
                  <label className="form-label" htmlFor="otp">Email OTP</label>
                  <input
                    id="otp"
                    value={otp}
                    onChange={(e) => setOtp(e.target.value)}
                    placeholder="Enter 6-digit code"
                    maxLength={6}
                    inputMode="numeric"
                    pattern="[0-9]{6}"
                    required
                  />
                  {errors.otp && <p className="error">{errors.otp}</p>}
                </div>

                <div className="form-group">
                  <label className="form-label" htmlFor="newPassword">New password</label>
                  <input
                    id="newPassword"
                    type="password"
                    value={newPassword}
                    onChange={(e) => setNewPassword(e.target.value)}
                    placeholder="8+ chars, upper, lower, number, symbol"
                    required
                    minLength={8}
                    autoComplete="new-password"
                  />
                  {errors.newPassword && <p className="error">{errors.newPassword}</p>}
                </div>

                <div className="form-group">
                  <label className="form-label" htmlFor="confirmPassword">Confirm new password</label>
                  <input
                    id="confirmPassword"
                    type="password"
                    value={confirmPassword}
                    onChange={(e) => setConfirmPassword(e.target.value)}
                    placeholder="Re-enter new password"
                    required
                    minLength={8}
                    autoComplete="new-password"
                  />
                  {errors.confirmPassword && <p className="error">{errors.confirmPassword}</p>}
                </div>
              </>
            )}

            <button type="submit" className="auth-submit-btn" disabled={loading || !otpSent}>
              {loading ? "Updating..." : "Reset password"}
            </button>
            {errors.general && <div className="auth-general-error">{errors.general}</div>}
          </form>

          <div className="auth-link">
            Remembered it? <Link to="/login"> Sign in</Link>
          </div>
        </div>
      </div>
    </div>
  );
}

export default ForgotPassword;
