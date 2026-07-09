import { useCallback, useEffect, useRef, useState } from "react";

function pickInterviewerVoice() {
  const voices = window.speechSynthesis?.getVoices() || [];
  if (voices.length === 0) return null;

  const preferred = [
    "Google US English",
    "Microsoft David",
    "Microsoft Mark",
    "Daniel",
    "Samantha",
    "Karen",
  ];

  for (const name of preferred) {
    const match = voices.find((v) => v.name.includes(name));
    if (match) return match;
  }

  return (
    voices.find((v) => v.lang.startsWith("en") && !v.localService) ||
    voices.find((v) => v.lang.startsWith("en")) ||
    voices[0]
  );
}

export function useInterviewerSpeech() {
  const [isSpeaking, setIsSpeaking] = useState(false);
  const [voicesReady, setVoicesReady] = useState(false);
  const resolveRef = useRef(null);

  useEffect(() => {
    if (!window.speechSynthesis) return;

    const onVoices = () => {
      pickInterviewerVoice();
      setVoicesReady(true);
    };

    onVoices();
    window.speechSynthesis.addEventListener("voiceschanged", onVoices);
    return () => {
      window.speechSynthesis.removeEventListener("voiceschanged", onVoices);
      window.speechSynthesis.cancel();
    };
  }, []);

  const cancel = useCallback(() => {
    if (!window.speechSynthesis) return;
    window.speechSynthesis.cancel();
    setIsSpeaking(false);
    resolveRef.current?.();
    resolveRef.current = null;
  }, []);

  const speak = useCallback(
    (text) =>
      new Promise((resolve) => {
        if (!window.speechSynthesis || !text?.trim()) {
          resolve();
          return;
        }

        cancel();

        const utterance = new SpeechSynthesisUtterance(text.trim());
        const voice = pickInterviewerVoice();
        if (voice) utterance.voice = voice;
        utterance.rate = 0.92;
        utterance.pitch = 0.95;
        utterance.volume = 0.65;
        utterance.lang = voice?.lang || "en-US";

        resolveRef.current = resolve;

        utterance.onstart = () => setIsSpeaking(true);
        utterance.onend = () => {
          setIsSpeaking(false);
          resolveRef.current = null;
          resolve();
        };
        utterance.onerror = () => {
          setIsSpeaking(false);
          resolveRef.current = null;
          resolve();
        };

        window.speechSynthesis.speak(utterance);
      }),
    [cancel]
  );

  return { speak, cancel, isSpeaking, voicesReady };
}

export function buildWelcomeMessage(company, role, questionCount) {
  return `Hello, and welcome to your ${company} interview for the ${role} position. I will be your interviewer today. We have ${questionCount} questions, and I will read each one aloud. Please listen carefully, then answer when I am finished. Let's begin.`;
}

export function buildQuestionSpeech(index, total, question) {
  if (index === 0) {
    return `Here is your first question. ${question}`;
  }
  if (index === total - 1) {
    return `And here is your final question. ${question}`;
  }
  return `Question ${index + 1}. ${question}`;
}

export function buildClosingMessage() {
  return "Thank you. That concludes our interview. Please submit your answers when you are ready.";
}
