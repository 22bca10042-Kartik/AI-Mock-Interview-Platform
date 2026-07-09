import { authFetch } from "./api";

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

export const COMPANIES = [
  "Google",
  "Amazon",
  "Microsoft",
  "Meta",
  "Apple",
  "Netflix",
  "Adobe",
  "Uber",
  "Flipkart",
  "TCS",
  "Infosys",
  "Wipro",
  "Other",
];

export const DURATION_PRESETS = [15, 20, 30, 45, 60];
