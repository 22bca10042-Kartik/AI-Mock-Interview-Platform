import { authFetch } from "./api";
import { COMPANIES as COMPANY_OPTIONS } from "../config/companies";

function jsonHeaders() {
  return { "Content-Type": "application/json" };
}

export async function startLiveInterview(payload) {
  const res = await authFetch("/api/ai/live/start", {
    method: "POST",
    headers: jsonHeaders(),
    body: JSON.stringify(payload),
  });
  if (!res.ok) throw new Error("Failed to start interview");
  return res.json();
}

export async function sendLiveTurn(payload) {
  const res = await authFetch("/api/ai/live/turn", {
    method: "POST",
    headers: jsonHeaders(),
    body: JSON.stringify(payload),
  });
  if (!res.ok) throw new Error("Failed to process answer");
  return res.json();
}

export async function transcribeAudio(payload) {
  const res = await authFetch("/api/ai/transcribe", {
    method: "POST",
    headers: jsonHeaders(),
    body: JSON.stringify(payload),
  });
  if (!res.ok) throw new Error("Transcription failed");
  return res.text();
}

export async function evaluateLiveInterview(payload) {
  const res = await authFetch("/api/ai/live/evaluate", {
    method: "POST",
    headers: jsonHeaders(),
    body: JSON.stringify(payload),
  });
  if (!res.ok) throw new Error("Failed to evaluate interview");
  return res.text();
}

/** Fetch interviewer voice audio from backend TTS. */
export async function speakInterviewerText(text) {
  const res = await authFetch("/api/ai/tts", {
    method: "POST",
    headers: jsonHeaders(),
    body: JSON.stringify({ text }),
  });
  if (!res.ok) throw new Error("TTS failed");
  const contentType = res.headers.get("Content-Type") || "audio/mpeg";
  const blob = await res.blob();
  return { blob, contentType };
}

/** String names for dropdowns (video interview + legacy). */
export const COMPANIES = COMPANY_OPTIONS.map((c) => c.name);

export const DURATION_PRESETS = [15, 20, 30, 45, 60];
