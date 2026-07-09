import { useState, useEffect } from "react";
import { signup, sendOtp } from "../services/authService";
import { useNavigate, Link } from "react-router-dom";
import { Sparkles, Mic, FileText, BarChart3, Mail } from "lucide-react";
import { BRAND_NAME, BRAND_TAGLINE } from "../config/brand";
import "../auth.css";

const RESEND_COOLDOWN = 60;

function Register() {
  const navigate = useNavigate();

  const [user, setUser] = useState({
    name: "",
    email: "",
    password: "",
    otp: "",
    role: "STUDENT"
  });
  const [confirmPassword, setConfirmPassword] = useState("");

  const [errors, setErrors] = useState({});
  const [loading, setLoading] = useState(false);
  const [otpSent, setOtpSent] = useState(false);
  const [otpLoading, setOtpLoading] = useState(false);
  const [otpMessage, setOtpMessage] = useState("");
  const [resendCooldown, setResendCooldown] = useState(0);

  useEffect(() => {
    if (resendCooldown <= 0) return;
    const timer = setTimeout(() => setResendCooldown((c) => c - 1), 1000);
    return () => clearTimeout(timer);
  }, [resendCooldown]);

  const handleChange = (e) => {
    setUser({ ...user, [e.target.name]: e.target.value });
    if (e.target.name === "email") {
      setOtpSent(false);
      setOtpMessage("");
      setResendCooldown(0);
    }
  };

  const handleSendOtp = async () => {
    setErrors({});
    setOtpMessage("");
    if (!user.email.trim()) {
      setErrors({ email: "Enter your email first" });
      return;
    }
    if (resendCooldown > 0) return;

    setOtpLoading(true);
    try {
      const res = await sendOtp(user.email.trim());
      setOtpSent(true);
      setOtpMessage(res.data.message || "OTP sent to your email");
      setResendCooldown(RESEND_COOLDOWN);
    } catch (error) {
      const data = error.response?.data;
      const msg =
        (typeof data === "object" && data?.message) ||
        (typeof data === "string" && data) ||
        error.message ||
        "Could not send OTP. Please try again.";
      setErrors({ email: msg });
    } finally {
      setOtpLoading(false);
    }
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    setErrors({});

    if (!otpSent) {
      setErrors({ otp: "Please send and enter the OTP sent to your email" });
      return;
    }
    if (!user.otp.trim()) {
      setErrors({ otp: "OTP is required" });
      return;
    }
    if (user.password.length < 5) {
      setErrors({ password: "Password must be at least 5 characters" });
      return;
    }
    if (user.password !== confirmPassword) {
      setErrors({ confirmPassword: "Passwords do not match" });
      return;
    }

    setLoading(true);
    try {
      await signup({ ...user, email: user.email.trim().toLowerCase() });
      navigate("/login");
    } catch (error) {
      const data = error.response?.data;
      if (typeof data === "object") {
        setErrors(data);
      } else {
        setErrors({ general: data || "Registration failed" });
      }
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
    <div className="auth-page">
      <div className="auth-branding">
        <div className="auth-branding-content">
          <div className="auth-logo">
            <div className="auth-logo-icon"><Sparkles size={22} /></div>
            <span>{BRAND_NAME}</span>
          </div>
          <h2>Start your interview journey</h2>
          <p>Join thousands of candidates preparing smarter with AI-driven mock interviews and personalized feedback.</p>
          <ul className="auth-features">
            <li><div className="auth-feature-icon"><Mic size={16} /></div>Practice with role-specific questions</li>
            <li><div className="auth-feature-icon"><FileText size={16} /></div>Upload and optimize your resume</li>
            <li><div className="auth-feature-icon"><BarChart3 size={16} /></div>Track your progress over time</li>
          </ul>
        </div>
      </div>

      <div className="auth-form-side">
        <div className="auth-card">
          <h1>Create account</h1>
          <p className="auth-subtitle">We&apos;ll send a verification code to your email</p>

          <form onSubmit={handleSubmit}>
            <div className="form-group">
              <label className="form-label" htmlFor="name">Full name</label>
              <input id="name" name="name" placeholder="Rahul Sharma" value={user.name}
                onChange={handleChange} required />
              {errors.name && <p className="error">{errors.name}</p>}
            </div>

            <div className="form-group">
              <label className="form-label" htmlFor="email">Email</label>
              <div className="otp-email-row">
                <input id="email" type="email" name="email" placeholder="you@example.com"
                  value={user.email} onChange={handleChange} required />
                <button type="button" className="otp-send-btn" onClick={handleSendOtp}
                  disabled={otpLoading || !user.email.trim() || resendCooldown > 0}>
                  <Mail size={16} />
                  {resendLabel}
                </button>
              </div>
              {errors.email && <p className="error">{errors.email}</p>}
              {otpMessage && <p className="otp-success">{otpMessage}</p>}
            </div>

            {otpSent && (
              <div className="form-group">
                <label className="form-label" htmlFor="otp">Email OTP</label>
                <input id="otp" name="otp" placeholder="Enter 6-digit code from your email"
                  value={user.otp} onChange={handleChange} maxLength={6} inputMode="numeric"
                  pattern="[0-9]{6}" required />
                {errors.otp && <p className="error">{errors.otp}</p>}
              </div>
            )}

            <div className="form-group">
              <label className="form-label" htmlFor="password">Password</label>
              <input id="password" type="password" name="password" placeholder="Create a strong password"
                value={user.password} onChange={handleChange} required minLength={5} />
              {errors.password && <p className="error">{errors.password}</p>}
            </div>

            <div className="form-group">
              <label className="form-label" htmlFor="confirmPassword">Confirm password</label>
              <input id="confirmPassword" type="password" name="confirmPassword"
                placeholder="Re-enter your password"
                value={confirmPassword}
                onChange={(e) => {
                  setConfirmPassword(e.target.value);
                  if (errors.confirmPassword) {
                    setErrors((prev) => ({ ...prev, confirmPassword: undefined }));
                  }
                }}
                required minLength={5} />
              {errors.confirmPassword && <p className="error">{errors.confirmPassword}</p>}
            </div>

            <button type="submit" className="auth-submit-btn" disabled={loading || !otpSent}>
              {loading ? "Creating account..." : "Create account"}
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
