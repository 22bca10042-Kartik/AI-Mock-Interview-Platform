import { useCallback, useEffect, useRef, useState } from "react";

const IGNORE_ERRORS = new Set(["no-speech", "aborted"]);

export function useVoiceAnswer({
  onTranscript,
  onAutoSubmit,
  autoSubmitMs = 4000,
  autoSubmitEnabled = false,
  acceptInput = true,
  keepAlive = false,
}) {
  const recognitionRef = useRef(null);
  const keepAliveRef = useRef(keepAlive);
  const acceptInputRef = useRef(acceptInput);
  const autoSubmitEnabledRef = useRef(autoSubmitEnabled);
  const onTranscriptRef = useRef(onTranscript);
  const onAutoSubmitRef = useRef(onAutoSubmit);
  const lastTextRef = useRef("");
  const silenceTimerRef = useRef(null);
  const mountedRef = useRef(true);
  const prevAcceptRef = useRef(false);

  const [micActive, setMicActive] = useState(false);
  const [supported, setSupported] = useState(true);
  const [interimText, setInterimText] = useState("");

  keepAliveRef.current = keepAlive;
  acceptInputRef.current = acceptInput;
  autoSubmitEnabledRef.current = autoSubmitEnabled;
  onTranscriptRef.current = onTranscript;
  onAutoSubmitRef.current = onAutoSubmit;

  const clearSilenceTimer = useCallback(() => {
    if (silenceTimerRef.current) {
      clearTimeout(silenceTimerRef.current);
      silenceTimerRef.current = null;
    }
  }, []);

  const scheduleAutoSubmit = useCallback(
    (text) => {
      clearSilenceTimer();
      if (!autoSubmitEnabledRef.current || !acceptInputRef.current) return;
      if (!onAutoSubmitRef.current) return;

      const trimmed = text.trim();
      if (trimmed.length < 3) return;

      silenceTimerRef.current = setTimeout(() => {
        if (!acceptInputRef.current || !autoSubmitEnabledRef.current) return;
        const latest = lastTextRef.current.trim();
        if (latest.length >= 3) {
          onAutoSubmitRef.current?.(latest);
        }
      }, autoSubmitMs);
    },
    [autoSubmitMs, clearSilenceTimer]
  );

  const publish = useCallback(
    (text) => {
      const trimmed = text.trim();
      lastTextRef.current = trimmed;
      setInterimText(trimmed);
      onTranscriptRef.current?.(trimmed);
      if (trimmed) scheduleAutoSubmit(trimmed);
    },
    [scheduleAutoSubmit]
  );

  const stopRecognitionInstance = useCallback(() => {
    try {
      recognitionRef.current?.stop();
    } catch {
      /* ignore */
    }
    recognitionRef.current = null;
  }, []);

  const createRecognition = useCallback(() => {
    const SpeechRecognition =
      window.SpeechRecognition || window.webkitSpeechRecognition;
    if (!SpeechRecognition) {
      setSupported(false);
      return null;
    }

    const recognition = new SpeechRecognition();
    recognition.continuous = true;
    recognition.interimResults = true;
    recognition.lang = "en-US";

    recognition.onstart = () => setMicActive(true);

    recognition.onresult = (event) => {
      if (!acceptInputRef.current) return;

      let transcript = "";
      for (let i = 0; i < event.results.length; i++) {
        transcript += event.results[i][0].transcript;
      }
      publish(transcript);
    };

    recognition.onerror = (event) => {
      if (event.error === "not-allowed") {
        keepAliveRef.current = false;
        setMicActive(false);
        return;
      }
      if (IGNORE_ERRORS.has(event.error)) return;

      if (keepAliveRef.current && mountedRef.current) {
        stopRecognitionInstance();
        setTimeout(() => startRecognitionRef.current(), 500);
      }
    };

    recognition.onend = () => {
      if (!keepAliveRef.current || !mountedRef.current) {
        setMicActive(false);
        return;
      }
      stopRecognitionInstance();
      setTimeout(() => {
        if (keepAliveRef.current && mountedRef.current) {
          startRecognitionRef.current();
        }
      }, 150);
    };

    return recognition;
  }, [publish, stopRecognitionInstance]);

  const startRecognitionRef = useRef(() => false);

  const startRecognition = useCallback(() => {
    if (!keepAliveRef.current) return false;

    const recognition = createRecognition();
    if (!recognition) return false;

    try {
      recognitionRef.current = recognition;
      recognition.start();
      setMicActive(true);
      return true;
    } catch {
      stopRecognitionInstance();
      return false;
    }
  }, [createRecognition, stopRecognitionInstance]);

  startRecognitionRef.current = startRecognition;

  const resumeCapture = useCallback(() => {
    lastTextRef.current = "";
    setInterimText("");
    clearSilenceTimer();
    stopRecognitionInstance();
    if (keepAliveRef.current) {
      setTimeout(() => startRecognitionRef.current(), 200);
    }
  }, [clearSilenceTimer, stopRecognitionInstance]);

  const stopListening = useCallback(() => {
    keepAliveRef.current = false;
    clearSilenceTimer();
    stopRecognitionInstance();
    setMicActive(false);
    setInterimText("");
    lastTextRef.current = "";
  }, [clearSilenceTimer, stopRecognitionInstance]);

  const resetTranscript = useCallback(() => {
    lastTextRef.current = "";
    setInterimText("");
    clearSilenceTimer();
  }, [clearSilenceTimer]);

  useEffect(() => {
    mountedRef.current = true;
    return () => {
      mountedRef.current = false;
    };
  }, []);

  useEffect(() => {
    if (keepAlive) {
      keepAliveRef.current = true;
      startRecognition();
    }
  }, [keepAlive, startRecognition]);

  // Fresh mic session each time it becomes the candidate's turn
  useEffect(() => {
    if (acceptInput && !prevAcceptRef.current && keepAlive) {
      resumeCapture();
    }
    prevAcceptRef.current = acceptInput;
  }, [acceptInput, keepAlive, resumeCapture]);

  return {
    isListening: micActive,
    supported,
    interimText,
    startListening: (opts = {}) => {
      if (opts.keepAlive !== undefined) keepAliveRef.current = opts.keepAlive;
      return startRecognition();
    },
    stopListening,
    resetTranscript,
    resumeCapture,
  };
}
