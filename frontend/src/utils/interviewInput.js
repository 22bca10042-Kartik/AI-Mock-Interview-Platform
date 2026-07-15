/** Parse AI numbered question lines and return exactly the requested count. */
export function parseNumberedQuestions(text, expectedCount) {
  const lines = (text || "")
    .split(/\r?\n/)
    .map((l) => l.trim())
    .filter(Boolean);

  const parsed = [];
  for (const line of lines) {
    const q = line
      .replace(/^(?:Q?\d+[\.\):\-]\s*|[-*•]\s*)/i, "")
      .trim();
    if (q.length < 8) continue;
    if (/^(here are|below are|questions? for|interview questions?)/i.test(q)) continue;
    parsed.push(q);
  }

  const n = Number(expectedCount);
  if (Number.isFinite(n) && n > 0) {
    return parsed.slice(0, n);
  }
  return parsed;
}

export function isLabelText(value) {
  const v = (value || "").trim();
  if (v.length < 2 || v.length > 80) return false;
  if (!/\p{L}/u.test(v)) return false;
  if (/^[\d\s.+-]+$/.test(v)) return false;
  return true;
}

export function labelTextError(fieldName) {
  return `${fieldName} must be words (letters), not numbers only.`;
}

export function sanitizeLabelInput(value) {
  return (value || "").replace(/[^\p{L}\p{M}0-9 .,'/&()\-+]/gu, "");
}
