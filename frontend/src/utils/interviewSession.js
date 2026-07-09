export function readSession(key) {
  try {
    const raw = sessionStorage.getItem(key);
    if (!raw) return null;
    return JSON.parse(raw);
  } catch {
    return null;
  }
}

export function writeSession(key, data) {
  sessionStorage.setItem(key, JSON.stringify(data));
}

export function clearSessionStorage(key, flagKey) {
  sessionStorage.removeItem(key);
  if (flagKey) sessionStorage.removeItem(flagKey);
}

export function hydrateSession({ sessionKey, flagKey, isValid }) {
  const saved = readSession(sessionKey);
  if (saved && isValid(saved)) {
    if (flagKey) sessionStorage.setItem(flagKey, "true");
    return saved;
  }
  if (flagKey && sessionStorage.getItem(flagKey) === "true") {
    clearSessionStorage(sessionKey, flagKey);
  }
  return null;
}

export const VIDEO_SESSION_KEY = "videoInterviewSession";
export const VIDEO_SESSION_FLAG = "interviewRunning";

export function hydrateVideoSession() {
  return hydrateSession({
    sessionKey: VIDEO_SESSION_KEY,
    flagKey: VIDEO_SESSION_FLAG,
    isValid: (data) => data?.inProgress && Array.isArray(data.conversation) && data.conversation.length > 0,
  });
}

export function clearVideoSession() {
  clearSessionStorage(VIDEO_SESSION_KEY, VIDEO_SESSION_FLAG);
}
