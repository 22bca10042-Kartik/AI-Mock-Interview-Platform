import { useCallback, useEffect, useRef, useState } from "react";
import { speakInterviewerText } from "../services/interviewService";

/** Remove AI placeholders like [candidate name] before speaking / displaying. */
export function sanitizeSpeakText(text, candidateName = "") {
  if (!text) return "";
  const name = (candidateName || "").trim();
  let out = String(text);

  const replacements = [
    [/\[[\s]*candidate[\s_-]*name[\s]*\]/gi, name || "there"],
    [/\[[\s]*your[\s_-]*name[\s]*\]/gi, name || "there"],
    [/\[[\s]*name[\s]*\]/gi, name || "there"],
    [/\[[\s]*my[\s_-]*name[\s]*\]/gi, "Alex"],
    [/\[[\s]*interviewer[\s_-]*name[\s]*\]/gi, "Alex"],
    [/\[[\s]*company[\s]*\]/gi, "the company"],
    [/\[[\s]*position[\s]*\]/gi, "this role"],
    [/\[[\s]*role[\s]*\]/gi, "this role"],
  ];

  for (const [re, val] of replacements) {
    out = out.replace(re, val);
  }

  return out.replace(/\[[^\]]{1,40}\]/g, "").replace(/\s{2,}/g, " ").trim();
}

function wait(ms) {
  return new Promise((r) => setTimeout(r, ms));
}

/**
 * Interviewer voice via server MP3/WAV (playable with camera + fullscreen).
 * Browser speechSynthesis is fallback only.
 */
export function useInterviewerSpeech() {
  const [isSpeaking, setIsSpeaking] = useState(false);
  const audioRef = useRef(null);
  const audioCtxRef = useRef(null);
  const objectUrlRef = useRef(null);
  const generationRef = useRef(0);

  useEffect(() => {
    return () => {
      generationRef.current += 1;
      stopAudio();
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const stopAudio = () => {
    if (audioRef.current) {
      try {
        audioRef.current.onended = null;
        audioRef.current.onerror = null;
        audioRef.current.pause();
        audioRef.current.removeAttribute("src");
        audioRef.current.load();
      } catch {
        /* ignore */
      }
      audioRef.current = null;
    }
    if (objectUrlRef.current) {
      URL.revokeObjectURL(objectUrlRef.current);
      objectUrlRef.current = null;
    }
    try {
      window.speechSynthesis?.cancel();
    } catch {
      /* ignore */
    }
    setIsSpeaking(false);
  };

  const cancel = useCallback(() => {
    generationRef.current += 1;
    stopAudio();
  }, []);

  /** Must run inside Start Interview click. */
  const unlock = useCallback(async () => {
    try {
      const Ctx = window.AudioContext || window.webkitAudioContext;
      if (Ctx) {
        if (!audioCtxRef.current || audioCtxRef.current.state === "closed") {
          audioCtxRef.current = new Ctx();
        }
        const ctx = audioCtxRef.current;
        if (ctx.state === "suspended") await ctx.resume();

        // Audible soft beep proves speakers work
        const osc = ctx.createOscillator();
        const gain = ctx.createGain();
        osc.frequency.value = 880;
        gain.gain.value = 0.08;
        osc.connect(gain);
        gain.connect(ctx.destination);
        osc.start();
        gain.gain.exponentialRampToValueAtTime(0.0001, ctx.currentTime + 0.15);
        osc.stop(ctx.currentTime + 0.16);
      }
    } catch {
      /* ignore */
    }

    // Pre-create unlock Audio element for autoplay policy
    try {
      const a = new Audio();
      a.volume = 1;
      audioRef.current = a;
    } catch {
      /* ignore */
    }
  }, []);

  const playBlob = (blob, gen) =>
    new Promise((resolve) => {
      if (gen !== generationRef.current) {
        resolve(false);
        return;
      }
      if (!blob || blob.size < 200) {
        resolve(false);
        return;
      }

      if (objectUrlRef.current) {
        URL.revokeObjectURL(objectUrlRef.current);
        objectUrlRef.current = null;
      }

      const url = URL.createObjectURL(blob);
      objectUrlRef.current = url;
      const audio = new Audio();
      audio.preload = "auto";
      audio.volume = 1;
      audio.src = url;
      audioRef.current = audio;

      let settled = false;
      const done = (ok) => {
        if (settled) return;
        settled = true;
        if (gen === generationRef.current) setIsSpeaking(false);
        resolve(ok);
      };

      audio.onplaying = () => {
        if (gen === generationRef.current) setIsSpeaking(true);
      };
      audio.onended = () => done(true);
      audio.onerror = () => done(false);

      const tryPlay = () => {
        audio
          .play()
          .then(() => {
            if (gen === generationRef.current) setIsSpeaking(true);
          })
          .catch(() => done(false));
      };

      // Some browsers need canplay before play()
      audio.oncanplaythrough = tryPlay;
      audio.load();
      // Fallback if canplaythrough already fired
      setTimeout(() => {
        if (!settled && audio.paused) tryPlay();
      }, 300);
    });

  const speakViaBrowser = async (cleaned, gen) => {
    if (!window.speechSynthesis || gen !== generationRef.current) return false;
    await wait(60);
    if (gen !== generationRef.current) return false;

    return new Promise((resolve) => {
      const utter = new SpeechSynthesisUtterance(cleaned);
      utter.rate = 0.95;
      utter.pitch = 1;
      utter.volume = 1;
      utter.lang = "en-US";
      const voices = window.speechSynthesis.getVoices() || [];
      const voice =
        voices.find((v) => v.name.includes("Microsoft David")) ||
        voices.find((v) => v.name.includes("Google US English")) ||
        voices.find((v) => v.lang?.startsWith("en")) ||
        null;
      if (voice) utter.voice = voice;

      let settled = false;
      const done = (ok) => {
        if (settled) return;
        settled = true;
        if (gen === generationRef.current) setIsSpeaking(false);
        resolve(ok);
      };

      utter.onstart = () => {
        if (gen === generationRef.current) setIsSpeaking(true);
      };
      utter.onend = () => done(true);
      utter.onerror = () => done(false);

      window.speechSynthesis.cancel();
      window.speechSynthesis.speak(utter);
      setTimeout(() => {
        if (!settled && !window.speechSynthesis.speaking) done(false);
      }, 2000);
    });
  };

  const speak = useCallback(async (text, candidateName = "") => {
    const cleaned = sanitizeSpeakText(text, candidateName);
    if (!cleaned) return;

    const gen = ++generationRef.current;
    stopAudio();
    setIsSpeaking(true);

    // Resume audio context if still suspended
    try {
      if (audioCtxRef.current?.state === "suspended") {
        await audioCtxRef.current.resume();
      }
    } catch {
      /* ignore */
    }

    try {
      const { blob } = await speakInterviewerText(cleaned);
      if (gen !== generationRef.current) return;
      const ok = await playBlob(blob, gen);
      if (ok || gen !== generationRef.current) return;
    } catch (e) {
      console.warn("Server TTS failed:", e);
    }

    if (gen !== generationRef.current) return;
    const okBrowser = await speakViaBrowser(cleaned, gen);
    if (!okBrowser && gen === generationRef.current) {
      setIsSpeaking(false);
      console.warn("Browser TTS also failed — check system volume / muted tab");
    }
  }, []);

  return { speak, cancel, unlock, isSpeaking, voicesReady: true };
}

export function buildWelcomeMessage(company, role, questionCount) {
  return `Hello, and welcome to your ${company} interview for the ${role} position. I will be your interviewer today. We have ${questionCount} questions, and I will read each one aloud. Please listen carefully, then answer when I am finished. Let's begin.`;
}

export function buildQuestionSpeech(index, total, question) {
  if (index === 0) return `Here is your first question. ${question}`;
  if (index === total - 1) return `And here is your final question. ${question}`;
  return `Question ${index + 1}. ${question}`;
}

export function buildClosingMessage() {
  return "Thank you. That concludes our interview. Please submit your answers when you are ready.";
}
