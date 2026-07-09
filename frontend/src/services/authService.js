import axios from "axios";
import { API_BASE } from "../config/api";

const API = `${API_BASE}/auth`;

export const sendOtp = (email) => {
  return axios.post(`${API}/send-otp`, { email });
};

export const signup = (user) => {
  return axios.post(`${API}/register`, user);
};

export const login = (user) => {
  return axios.post(`${API}/login`, user);
};
