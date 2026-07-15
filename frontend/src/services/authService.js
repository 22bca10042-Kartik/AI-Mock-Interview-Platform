import axios from "axios";
import { API_BASE } from "../config/api";
import { getDeviceId } from "./deviceService";

const API = `${API_BASE}/auth`;

export const sendOtp = (email) => {
  return axios.post(`${API}/send-otp`, { email });
};

export const checkUsername = (username) => {
  return axios.get(`${API}/check-username`, { params: { username } });
};

export const checkReferral = (code) => {
  return axios.get(`${API}/check-referral`, {
    params: { code: (code || "").trim() },
  });
};

export const signup = (user) => {
  return axios.post(`${API}/register`, { ...user, deviceId: getDeviceId() });
};

export const login = (user) => {
  return axios.post(`${API}/login`, { ...user, deviceId: getDeviceId() });
};

export const sendForgotPasswordOtp = (email) => {
  return axios.post(`${API}/forgot-password/send-otp`, { email });
};

export const resetPassword = (payload) => {
  return axios.post(`${API}/forgot-password/reset`, payload);
};
