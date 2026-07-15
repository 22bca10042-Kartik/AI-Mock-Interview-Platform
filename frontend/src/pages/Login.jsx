import { useState, useEffect } from "react";
import { login } from "../services/authService";
import { saveUserProfile } from "../services/userService";
import { useNavigate, Link, useSearchParams, useLocation } from "react-router-dom";
import { Sparkles, Mic, FileText, BarChart3, Clock } from "lucide-react";
import { BRAND_NAME, BRAND_TAGLINE } from "../config/brand";
import "../auth.css";

const LOGIN_WAIT_SECONDS = 120;

function Login() {
  const navigate = useNavigate();
  const location = useLocation();
  const [searchParams] = useSearchParams();
  const [user, setUser] = useState({ email: "", password: "" });
  const [errors, setErrors] = useState({});
  const [loading, setLoading] = useState(false);
  const [loginWaitLeft, setLoginWaitLeft] = useState(0);
  const notice =
    location.state?.notice ||
    (searchParams.get("registered") === "1"
      ? "Your account is created. Please sign in to continue."
      : "");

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
    if (loginWaitLeft <= 0) return;
    const timer = setTimeout(() => setLoginWaitLeft((c) => c - 1), 1000);
    return () => clearTimeout(timer);
  }, [loginWaitLeft]);

  const formatWait = (seconds) => {
    const m = Math.floor(seconds / 60);
    const s = seconds % 60;
    return `${m}:${String(s).padStart(2, "0")}`;
  };

  const handleChange = (e) => {
    setUser({ ...user, [e.target.name]: e.target.value });
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    setErrors({});
    setLoginWaitLeft(LOGIN_WAIT_SECONDS);
    setLoading(true);

    const loginId = user.email.trim();
    try {
      const res = await login({
        email: loginId.includes("@") ? loginId.toLowerCase() : loginId,
        password: user.password,
      });
      const data = res.data;

      if (typeof data === "string") {
        if (data === "User not found" || data === "Invalid Password" || /does not exist/i.test(data)) {
          setLoginWaitLeft(0);
          setErrors({
            general:
              data === "User not found"
                ? "Email or username does not exist"
                : data,
          });
        } else {
          setLoginWaitLeft(0);
          localStorage.setItem("token", data);
          localStorage.setItem("email", loginId);
          navigate("/dashboard");
        }
        return;
      }

      if (data.message) {
        setLoginWaitLeft(0);
        setErrors({ general: data.message });
        return;
      }

      setLoginWaitLeft(0);
      localStorage.setItem("token", data.token);
      saveUserProfile({
        ...data.user,
        paymentSetupRequired: !!(
          data.user?.paymentSetupRequired ||
          data.user?.planStatus?.paymentSetupRequired
        ),
      });

      const setupRequired = !!(
        data.user?.paymentSetupRequired ||
        data.user?.planStatus?.paymentSetupRequired
      );
      if (setupRequired) {
        const plan =
          data.user?.preferredPlan ||
          data.user?.planStatus?.preferredPlan ||
          "PRO_MONTHLY";
        navigate(`/pricing?checkout=${encodeURIComponent(plan)}&fromSignup=1`);
        return;
      }
      navigate("/dashboard");
    } catch (error) {
      setLoginWaitLeft(0);
      const data = error.response?.data;
      const msg =
        (typeof data === "object" && (data.message || data.general)) ||
        (typeof data === "string" && data) ||
        "Login failed";
      setErrors({ general: msg });
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="auth-page auth-force-light">
      <div className="auth-branding">
        <div className="auth-branding-content">
          <div className="auth-logo">
            <div className="auth-logo-icon"><Sparkles size={22} /></div>
            <span>{BRAND_NAME}</span>
          </div>
          <h2>{BRAND_TAGLINE}</h2>
          <p>Practice realistic mock interviews, get instant AI feedback, and analyze your resume — all in one place.</p>
          <ul className="auth-features">
            <li><div className="auth-feature-icon"><Mic size={16} /></div>AI-powered mock interviews for any role</li>
            <li><div className="auth-feature-icon"><FileText size={16} /></div>Smart resume analysis and feedback</li>
            <li><div className="auth-feature-icon"><BarChart3 size={16} /></div>Detailed performance reports and history</li>
          </ul>
        </div>
      </div>

      <div className="auth-form-side">
        <div className="auth-card">
          <h1>Welcome back</h1>
          <p className="auth-subtitle">Sign in with your email or username</p>

          {notice && <div className="auth-notice">{notice}</div>}

          <form onSubmit={handleSubmit}>
            <div className="form-group">
              <label className="form-label" htmlFor="email">Email or username</label>
              <input
                id="email"
                type="text"
                name="email"
                placeholder="you@example.com or username"
                value={user.email}
                onChange={handleChange}
                required
                autoComplete="username"
              />
              {errors.email && <p className="error">{errors.email}</p>}
            </div>
            <div className="form-group">
              <label className="form-label" htmlFor="password">Password</label>
              <input id="password" type="password" name="password" placeholder="Enter your password"
                value={user.password} onChange={handleChange} required autoComplete="current-password" />
              {errors.password && <p className="error">{errors.password}</p>}
              <p className="auth-forgot-row">
                <Link to="/forgot-password">Forgot password?</Link>
              </p>
            </div>
            <button type="submit" className="auth-submit-btn" disabled={loading}>
              {loading ? "Signing in..." : "Sign in"}
            </button>
            {loginWaitLeft > 0 && (
              <div className="otp-wait-timer" role="status" aria-live="polite">
                <div className="otp-wait-top">
                  <Clock size={15} />
                  <span>
                    Connecting securely — hang on up to{" "}
                    <strong>{formatWait(loginWaitLeft)}</strong>
                  </span>
                </div>
                <div className="otp-wait-track" aria-hidden="true">
                  <div
                    className="otp-wait-fill"
                    style={{ width: `${(loginWaitLeft / LOGIN_WAIT_SECONDS) * 100}%` }}
                  />
                </div>
                <p className="otp-wait-hint">This helps the server wake up on free hosting.</p>
              </div>
            )}
            {errors.general && <div className="auth-general-error">{errors.general}</div>}
          </form>

          <div className="auth-link">
            Don&apos;t have an account? <Link to="/register"> Create one</Link>
          </div>
        </div>
      </div>
    </div>
  );
}

export default Login;
