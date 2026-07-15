/** Signup email format check only (no disposable / allowlist gate). */

const BASIC_EMAIL = /^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}$/;

export function validateSignupEmail(email) {
  if (!email || !email.trim()) {
    return "Enter your email first";
  }
  const normalized = email.trim().toLowerCase();
  if (!BASIC_EMAIL.test(normalized) || normalized.includes("..")) {
    return "Enter a valid email address";
  }
  const domain = normalized.split("@")[1] || "";
  if (!domain.includes(".")) {
    return "Enter a valid email address";
  }
  return null;
}

/** Professional password: 8+ chars, upper, lower, digit, special */
export function validatePassword(password) {
  if (!password) return "Password is required";
  if (password.length < 8) return "Password must be at least 8 characters";
  if (!/[a-z]/.test(password)) return "Include at least one lowercase letter";
  if (!/[A-Z]/.test(password)) return "Include at least one uppercase letter";
  if (!/[0-9]/.test(password)) return "Include at least one number";
  if (!/[^A-Za-z0-9]/.test(password)) return "Include at least one special character (!@#$%...)";
  return null;
}

export function validateUsername(username) {
  if (!username || !username.trim()) return "Username is required";
  const u = username.trim().toLowerCase();
  if (u.length < 3 || u.length > 24) return "Username must be 3–24 characters";
  if (!/^[a-z0-9._]+$/.test(u)) return "Use only letters, numbers, dots, and underscores";
  if (/^[._]|[._]$/.test(u)) return "Username cannot start or end with . or _";
  return null;
}

export function validatePhone(phone) {
  if (!phone || !phone.trim()) return "Phone number is required";
  const digits = phone.replace(/\D/g, "");
  if (digits.length < 7 || digits.length > 15) {
    return "Enter a valid phone number with country code";
  }
  return null;
}
