import axios from "axios";
import { API_BASE } from "../config/api";

const api = axios.create({
  baseURL: API_BASE,
});

api.interceptors.request.use((config) => {
  const token = localStorage.getItem("token");
  if (token) {
    config.headers.Authorization = `Bearer ${token}`;
  }
  return config;
});

api.interceptors.response.use(
  (response) => response,
  (error) => {
    if (error.response?.status === 401) {
      localStorage.clear();
      sessionStorage.clear();
      if (window.location.pathname !== "/login") {
        window.location.href = "/login";
      }
    }
    return Promise.reject(error);
  }
);

export { API_BASE };

export function authHeaders(extra = {}) {
  const token = localStorage.getItem("token");
  return {
    ...(token ? { Authorization: `Bearer ${token}` } : {}),
    ...extra,
  };
}

export async function authFetch(path, options = {}) {
  const isFormData = typeof FormData !== "undefined" && options.body instanceof FormData;
  const headers = authHeaders(
    options.body && !isFormData && !options.headers?.["Content-Type"]
      ? { "Content-Type": "application/json" }
      : {}
  );
  const res = await fetch(`${API_BASE}${path}`, {
    ...options,
    headers: { ...headers, ...(options.headers || {}) },
  });
  if (res.status === 401) {
    localStorage.clear();
    sessionStorage.clear();
    if (window.location.pathname !== "/login") {
      window.location.href = "/login";
    }
    throw new Error("Unauthorized");
  }
  return res;
}

export async function readApiResponse(response) {
  const text = await response.text();
  if (response.ok) return text;
  try {
    const json = JSON.parse(text);
    if (json.status === 403) return "Access denied. Please log in again.";
    if (json.message) return json.message;
    if (json.error) return `${json.error} (${json.status || response.status})`;
  } catch {
    /* plain text error */
  }
  return text || `Request failed (${response.status})`;
}

export default api;
