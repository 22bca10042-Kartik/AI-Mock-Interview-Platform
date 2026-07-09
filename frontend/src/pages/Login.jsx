import { useState } from "react";
import { login } from "../services/authService";
import { saveUserProfile } from "../services/userService";
import { useNavigate, Link } from "react-router-dom";
import { Sparkles, Mic, FileText, BarChart3 } from "lucide-react";
import { BRAND_NAME, BRAND_TAGLINE } from "../config/brand";
import "../auth.css";

function Login() {
  const navigate = useNavigate();
  const [user, setUser] = useState({ email: "", password: "" });
  const [errors, setErrors] = useState({});
  const [loading, setLoading] = useState(false);

  const handleChange = (e) => {
    setUser({ ...user, [e.target.name]: e.target.value });
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    setErrors({});
    setLoading(true);

    try {
      const res = await login(user);
      const data = res.data;

      if (typeof data === "string") {
        if (data === "User not found" || data === "Invalid Password") {
          setErrors({ general: data });
        } else {
          localStorage.setItem("token", data);
          localStorage.setItem("email", user.email);
          navigate("/dashboard");
        }
        return;
      }

      if (data.message) {
        setErrors({ general: data.message });
        return;
      }

      localStorage.setItem("token", data.token);
      saveUserProfile(data.user);
      navigate("/dashboard");
    } catch (error) {
      const data = error.response?.data;
      setErrors({
        general: typeof data === "object" ? data.general || "Login failed" : data || "Login failed"
      });
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="auth-page">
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
          <p className="auth-subtitle">Sign in to continue your interview prep</p>

          <form onSubmit={handleSubmit}>
            <div className="form-group">
              <label className="form-label" htmlFor="email">Email</label>
              <input id="email" type="email" name="email" placeholder="you@example.com"
                value={user.email} onChange={handleChange} required />
              {errors.email && <p className="error">{errors.email}</p>}
            </div>
            <div className="form-group">
              <label className="form-label" htmlFor="password">Password</label>
              <input id="password" type="password" name="password" placeholder="Enter your password"
                value={user.password} onChange={handleChange} required />
              {errors.password && <p className="error">{errors.password}</p>}
            </div>
            <button type="submit" className="auth-submit-btn" disabled={loading}>
              {loading ? "Signing in..." : "Sign in"}
            </button>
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
