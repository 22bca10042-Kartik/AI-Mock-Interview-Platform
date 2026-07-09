import { useCallback, useEffect, useRef, useState } from "react";
import { transcribeAudio } from "../services/interviewService";

const SPEECH_THRESHOLD = 2.5;
const SILENCE_MS = 3500;
const MIN_RECORD_MS = 500;

function blobToBase64(blob) {
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onloadend = () => {
      const result = reader.result;
      if (typeof result === "string") {
        resolve(result.split(",")[1] || "");
      } else {
        reject(new Error("Failed to read audio"));
      }
    };
    reader.onerror = reject;
    reader.readAsDataURL(blob);
  });
}

function normalizeMime(type) {
  if (!type) return "audio/webm";
  return type.split(";")[0].trim() || "audio/webm";
}

function getAudioOnlyStream(stream) {
  if (!stream) return null;
  const tracks = stream.getAudioTracks().filter((t) => t.readyState === "live");
  if (!tracks.length) return null;
  return new MediaStream(tracks);
}

function waitMs(ms) {
  return new Promise((r) => setTimeout(r, ms));
}

export function useGeminiVoice({
  stream,
  active,
  onAutoSubmit,
  onTranscriptReady,
  autoSubmitEnabled = true,
  silenceMs = SILENCE_MS,
}) {
  const [micActive, setMicActive] = useState(false);
  const [isRecording, setIsRecording] = useState(false);
  const [isTranscribing, setIsTranscribing] = useState(false);
  const [interimText, setInterimText] = useState("");
  const [volumeLevel, setVolumeLevel] = useState(0);
  const [error, setError] = useState(null);

  const streamRef = useRef(stream);
  const activeRef = useRef(active);
  const chunksRef = useRef([]);
  const recorderRef = useRef(null);
  const recordingStartRef = useRef(0);
  const lastSpeechRef = useRef(0);
  const heardSpeechRef = useRef(false);
  const transcribingRef = useRef(false);
  const shouldTranscribeRef = useRef(false);
  const rafRef = useRef(null);
  const audioCtxRef = useRef(null);
  const analyserRef = useRef(null);
  const onAutoSubmitRef = useRef(onAutoSubmit);
  const onTranscriptReadyRef = useRef(onTranscriptReady);
  const autoSubmitEnabledRef = useRef(autoSubmitEnabled);
  const sessionRef = useRef(0);

  streamRef.current = stream;
  activeRef.current = active;
  onAutoSubmitRef.current = onAutoSubmit;
  onTranscriptReadyRef.current = onTranscriptReady;
  autoSubmitEnabledRef.current = autoSubmitEnabled;

  const getVolume = useCallback(() => {
    const analyser = analyserRef.current;
    if (!analyser) return 0;
    const data = new Uint8Array(analyser.fftSize);
    analyser.getByteTimeDomainData(data);
    let sum = 0;
    for (let i = 0; i < data.length; i++) {
      const v = (data[i] - 128) / 128;
      sum += v * v;
    }
    return Math.sqrt(sum / data.length) * 100;
  }, []);

  const releaseRecorder = useCallback(async () => {
    const rec = recorderRef.current;
    if (!rec) return;
    recorderRef.current = null;
    if (rec.state === "recording") {
      await new Promise((resolve) => {
        rec.addEventListener("stop", resolve, { once: true });
        try {
          rec.stop();
        } catch {
          resolve();
        }
      });
    }
  }, []);

  const finishAndTranscribe = useCallback(async () => {
    if (transcribingRef.current) return;

    const chunks = [...chunksRef.current];
    chunksRef.current = [];
    shouldTranscribeRef.current = false;

    if (!chunks.length) {
      setError("No audio captured. Check your microphone in Windows sound settings.");
      setIsRecording(false);
      return;
    }

    const duration = Date.now() - recordingStartRef.current;
    if (duration < MIN_RECORD_MS) {
      setError("Recording too short. Speak longer, then tap Done speaking.");
      setIsRecording(false);
      return;
    }

    transcribingRef.current = true;
    setIsTranscribing(true);
    setIsRecording(false);
    setError(null);

    const mime = normalizeMime(chunks[0]?.type);
    const blob = new Blob(chunks, { type: mime });

    try {
      const base64 = await blobToBase64(blob);
      const text = await transcribeAudio({ audioBase64: base64, mimeType: mime });
      const trimmed = (text || "").trim();
      if (trimmed) {
        setInterimText((prev) => (prev && !autoSubmitEnabledRef.current ? `${prev} ${trimmed}` : trimmed));
        onTranscriptReadyRef.current?.(trimmed);
        if (autoSubmitEnabledRef.current && activeRef.current && onAutoSubmitRef.current) {
          onAutoSubmitRef.current(trimmed);
        }
      } else {
        setError(
          heardSpeechRef.current
            ? "Could not understand audio. Try again or tap Done speaking."
            : "No speech heard. Check the green volume bar moves when you talk."
        );
      }
    } catch {
      setError("Voice server error — is the backend running on port 8080?");
    } finally {
      transcribingRef.current = false;
      setIsTranscribing(false);
      if (activeRef.current && !autoSubmitEnabledRef.current) {
        waitMs(400).then(() => {
          if (activeRef.current && !autoSubmitEnabledRef.current) {
            startRecorderRef.current();
          }
        });
      }
    }
  }, []);

  const finishAndTranscribeRef = useRef(finishAndTranscribe);
  finishAndTranscribeRef.current = finishAndTranscribe;

  const startRecorder = useCallback(async () => {
    const input = streamRef.current;
    const audioStream = getAudioOnlyStream(input);
    if (!audioStream) {
      setError("No live microphone track. Re-allow mic in browser settings.");
      return false;
    }

    await releaseRecorder();
    await waitMs(150);

    chunksRef.current = [];
    shouldTranscribeRef.current = false;
    heardSpeechRef.current = false;
    lastSpeechRef.current = Date.now();

    const mimeCandidates = [
      null,
      "audio/webm",
      "audio/webm;codecs=opus",
      "audio/ogg;codecs=opus",
      "audio/mp4",
    ];

    for (const mime of mimeCandidates) {
      if (mime && !MediaRecorder.isTypeSupported(mime)) continue;

      try {
        const recorder = mime
          ? new MediaRecorder(audioStream, { mimeType: mime })
          : new MediaRecorder(audioStream);

        recorder.ondataavailable = (e) => {
          if (e.data?.size > 0) chunksRef.current.push(e.data);
        };

        recorder.onstop = () => {
          if (recorderRef.current === recorder) {
            recorderRef.current = null;
          }
          if (shouldTranscribeRef.current) {
            finishAndTranscribeRef.current();
          } else {
            chunksRef.current = [];
            setIsRecording(false);
          }
        };

        recorder.onerror = () => {
          setError("Recording error. Tap Done speaking to retry.");
          setIsRecording(false);
        };

        recorderRef.current = recorder;
        recordingStartRef.current = Date.now();
        recorder.start(500);
        setIsRecording(true);
        setError(null);
        return true;
      } catch {
        /* try next mime */
      }
    }

    setError("Could not start microphone recording. Try Chrome/Edge and allow mic.");
    setIsRecording(false);
    return false;
  }, [releaseRecorder]);

  const startRecorderRef = useRef(startRecorder);
  startRecorderRef.current = startRecorder;

  const forceSubmit = useCallback(() => {
    if (transcribingRef.current) return;
    if (recorderRef.current?.state === "recording") {
      shouldTranscribeRef.current = true;
      try {
        recorderRef.current.stop();
      } catch {
        /* ignore */
      }
    } else if (chunksRef.current.length) {
      shouldTranscribeRef.current = true;
      finishAndTranscribe();
    } else {
      startRecorderRef.current().then((ok) => {
        if (!ok) return;
        setTimeout(() => {
          if (recorderRef.current?.state === "recording") {
            shouldTranscribeRef.current = true;
            try {
              recorderRef.current.stop();
            } catch {
              /* ignore */
            }
          }
        }, 800);
      });
    }
  }, [finishAndTranscribe]);

  const resetTranscript = useCallback(async () => {
    setInterimText("");
    setError(null);
    setVolumeLevel(0);
    chunksRef.current = [];
    heardSpeechRef.current = false;
    shouldTranscribeRef.current = false;
    transcribingRef.current = false;
    setIsTranscribing(false);
    await releaseRecorder();
    setIsRecording(false);
  }, [releaseRecorder]);

  useEffect(() => {
    const tracks = stream?.getAudioTracks?.() || [];
    setMicActive(tracks.some((t) => t.enabled && t.readyState === "live"));
  }, [stream]);

  useEffect(() => {
    const session = ++sessionRef.current;

    if (!stream || !active) {
      if (rafRef.current) cancelAnimationFrame(rafRef.current);
      shouldTranscribeRef.current = false;
      releaseRecorder();
      setIsRecording(false);
      setVolumeLevel(0);
      if (audioCtxRef.current) {
        audioCtxRef.current.close().catch(() => {});
        audioCtxRef.current = null;
        analyserRef.current = null;
      }
      return;
    }

    let closed = false;

    const setup = async () => {
      setInterimText("");
      setError(null);
      setVolumeLevel(0);
      chunksRef.current = [];
      heardSpeechRef.current = false;
      shouldTranscribeRef.current = false;
      transcribingRef.current = false;
      setIsTranscribing(false);

      const audioStream = getAudioOnlyStream(stream);
      if (!audioStream) {
        setError("Microphone not available. Refresh and allow mic access.");
        return;
      }

      const ctx = new AudioContext();
      audioCtxRef.current = ctx;
      try {
        await ctx.resume();
      } catch {
        /* ignore */
      }

      if (closed || session !== sessionRef.current) {
        ctx.close().catch(() => {});
        return;
      }

      try {
        const source = ctx.createMediaStreamSource(audioStream);
        const analyser = ctx.createAnalyser();
        analyser.fftSize = 1024;
        source.connect(analyser);
        analyserRef.current = analyser;
      } catch {
        setError("Audio analyser failed. You can still tap Done speaking.");
      }

      await waitMs(200);
      if (closed || session !== sessionRef.current) return;

      await startRecorderRef.current();

      const tick = () => {
        if (closed || session !== sessionRef.current || !activeRef.current) return;

        const vol = getVolume();
        setVolumeLevel(vol);
        const now = Date.now();

        if (vol >= SPEECH_THRESHOLD) {
          heardSpeechRef.current = true;
          lastSpeechRef.current = now;
        } else if (heardSpeechRef.current && recorderRef.current?.state === "recording") {
          if (now - lastSpeechRef.current >= silenceMs) {
            shouldTranscribeRef.current = true;
            try {
              recorderRef.current.stop();
            } catch {
              /* ignore */
            }
            return;
          }
        }

        rafRef.current = requestAnimationFrame(tick);
      };

      rafRef.current = requestAnimationFrame(tick);
    };

    setup();

    return () => {
      closed = true;
      if (rafRef.current) cancelAnimationFrame(rafRef.current);
      shouldTranscribeRef.current = false;
      releaseRecorder();
      if (audioCtxRef.current) {
        audioCtxRef.current.close().catch(() => {});
        audioCtxRef.current = null;
        analyserRef.current = null;
      }
    };
  }, [stream, active, silenceMs, getVolume, releaseRecorder]);

  const stopListening = useCallback(() => {
    resetTranscript();
    setMicActive(false);
  }, [resetTranscript]);

  return {
    isListening: micActive,
    supported: true,
    isRecording,
    isTranscribing,
    interimText,
    volumeLevel,
    error,
    resetTranscript,
    resumeCapture: resetTranscript,
    forceSubmit,
    stopListening,
  };
}
