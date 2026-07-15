import { useState, useEffect, useRef, useCallback } from "react";
import { useNavigate } from "react-router-dom";
import Editor from "@monaco-editor/react";
import {
  Video,
  Building2,
  Briefcase,
  Clock,
  Shield,
  Mic,
  AlertTriangle,
  Maximize,
  Send,
  Sparkles,
  XCircle,
  CheckCircle2,
  Volume2,
  UserRound,
  MessageSquare,
  Loader2,
  Code2,
} from "lucide-react";
import AIReport from "../components/AIReport";
import AppLayout from "../components/AppLayout";
import { FeaturePageGate } from "../components/FeatureLock";
import { usePlanAccess } from "../hooks/usePlanAccess";
import { useCamera } from "../hooks/useCamera";
import { useProctoring, requestFullscreen, exitFullscreen } from "../hooks/useProctoring";
import { useInterviewerSpeech, sanitizeSpeakText } from "../hooks/useInterviewerSpeech";
import { useGeminiVoice } from "../hooks/useGeminiVoice";
import {
  COMPANIES,
  DURATION_PRESETS,
  startLiveInterview,
  sendLiveTurn,
  evaluateLiveInterview,
} from "../services/interviewService";
import { BRAND_NAME, BRAND_TAGLINE } from "../config/brand";
import { useTheme } from "../context/ThemeContext";
import { getStoredUser } from "../services/userService";
import "../video-interview.css";
import {
  clearVideoSession,
  hydrateVideoSession,
  writeSession,
  VIDEO_SESSION_KEY,
  VIDEO_SESSION_FLAG,
} from "../utils/interviewSession";

const savedVideoSession = hydrateVideoSession();

const PHASE = { SETUP: "setup", READY: "ready", LIVE: "live", ENDED: "ended" };
const LIVE_STATE = { AI_SPEAKING: "ai", YOUR_TURN: "you", PROCESSING: "processing", IDLE: "idle" };

const CODE_TEMPLATES = {
  python: `def solve(nums):\n    # Write your solution here\n    pass\n`,
  javascript: `function solve(s) {\n  // Write your solution here\n}\n`,
  java: `class Solution {\n    public int solve(int[] nums) {\n        // Write your solution here\n        return 0;\n    }\n}\n`,
  cpp: `#include <bits/stdc++.h>\nusing namespace std;\n\nclass Solution {\npublic:\n    int solve(vector<int>& nums) {\n        // Write your solution here\n        return 0;\n    }\n};\n`,
  c: `#include <stdio.h>\n\nint solve(int* nums, int size) {\n    // Write your solution here\n    return 0;\n}\n`,
};

const MONACO_LANG = {
  python: "python",
  javascript: "javascript",
  java: "java",
  cpp: "cpp",
  c: "c",
};

function detectLanguageFromText(text) {
  const t = (text || "").toLowerCase();
  if (/\bjavascript\b|\bnode\.?js\b|\bjs\b/.test(t)) return "javascript";
  if (/\bjava\b/.test(t) && !/\bjavascript\b/.test(t)) return "java";
  if (/\bpython\b|\bpy\b/.test(t)) return "python";
  if (/\bc\+\+\b|\bcpp\b/.test(t)) return "cpp";
  if (/\b(in c|use c)\b/.test(t)) return "c";
  return null;
}

function isCodingClarification(text) {
  const t = (text || "").toLowerCase();
  if (detectLanguageFromText(text)) return true;
  return (
    t.includes("?") ||
    /\b(can i|could i|may i|want to|would like|prefer|switch|instead|use|in java|in python|in c\+\+)\b/.test(t)
  );
}

function applyLanguageTemplate(lang, setter) {
  setter(CODE_TEMPLATES[lang] || CODE_TEMPLATES.python);
}

function VideoInterview() {
  const { can, loading: planLoading } = usePlanAccess();
  const navigate = useNavigate();
  const { theme } = useTheme();
  const editorTheme = theme === "dark" ? "vs-dark" : "vs";
  const containerRef = useRef(null);
  const reportRef = useRef(null);
  const transcriptRef = useRef(null);
  const finishedRef = useRef(false);
  const liveStartedRef = useRef(false);
  const submittingRef = useRef(false);
  const submitAnswerRef = useRef(null);
  const submitClarificationRef = useRef(null);
  const clarificationTimerRef = useRef(null);
  const pendingClarificationRef = useRef(false);
  const verbalNotesRef = useRef("");
  const conversationRef = useRef([]);
  const questionTypeRef = useRef("theory");
  const liveStateRef = useRef(LIVE_STATE.IDLE);

  const [phase, setPhase] = useState(savedVideoSession?.inProgress ? PHASE.READY : PHASE.SETUP);
  const [company, setCompany] = useState(savedVideoSession?.company ?? "Google");
  const [customCompany, setCustomCompany] = useState(savedVideoSession?.customCompany ?? "");
  const [role, setRole] = useState(savedVideoSession?.role ?? "");
  const [difficulty, setDifficulty] = useState(savedVideoSession?.difficulty ?? "Medium");
  const [duration, setDuration] = useState(savedVideoSession?.duration ?? 30);
  const [customDuration, setCustomDuration] = useState(savedVideoSession?.customDuration ?? "");
  const [formError, setFormError] = useState("");

  const [conversation, setConversation] = useState(savedVideoSession?.conversation ?? []);
  const [liveState, setLiveState] = useState(LIVE_STATE.IDLE);
  const [currentLine, setCurrentLine] = useState(savedVideoSession?.currentLine ?? "");
  const [questionType, setQuestionType] = useState(savedVideoSession?.questionType ?? "theory");
  const [codeLanguage, setCodeLanguage] = useState(savedVideoSession?.codeLanguage ?? "python");
  const [code, setCode] = useState(savedVideoSession?.code ?? "");
  const [verbalNotes, setVerbalNotes] = useState("");
  const [timeLeft, setTimeLeft] = useState(savedVideoSession?.timeLeft ?? 0);
  const [micStream, setMicStream] = useState(null);
  const audioStreamRef = useRef(null);

  const [evaluating, setEvaluating] = useState(false);
  const [report, setReport] = useState("");
  const [terminatedEarly, setTerminatedEarly] = useState(false);
  const [terminateReason, setTerminateReason] = useState("");
  const [showResumeBanner, setShowResumeBanner] = useState(!!savedVideoSession?.inProgress);

  const resolvedCompany = company === "Other" ? customCompany.trim() : company;
  const effectiveDuration = customDuration
    ? Math.min(120, Math.max(5, parseInt(customDuration, 10) || 30))
    : duration;

  const { videoRef, active: cameraActive, error: cameraError, startCamera, stopCamera, attachStream } =
    useCamera();
  const { speak, cancel: cancelSpeech, unlock: unlockSpeech, isSpeaking } = useInterviewerSpeech();
  const candidateName =
    getStoredUser()?.name?.trim() ||
    localStorage.getItem("name") ||
    "";

  const handleAutoSubmit = useCallback((text) => {
    if (
      questionTypeRef.current === "theory" &&
      liveStateRef.current === LIVE_STATE.YOUR_TURN &&
      !submittingRef.current
    ) {
      submitAnswerRef.current?.(text);
    }
  }, []);

  const voiceActive =
    phase === PHASE.LIVE &&
    liveState === LIVE_STATE.YOUR_TURN &&
    (questionType === "theory" || questionType === "coding");

  const {
    isListening,
    isRecording,
    isTranscribing,
    interimText,
    error: voiceError,
    volumeLevel,
    stopListening,
    resetTranscript,
    forceSubmit,
  } = useGeminiVoice({
    stream: micStream,
    active: voiceActive,
    autoSubmitEnabled: questionType === "theory",
    onTranscriptReady: (text) => {
      if (questionTypeRef.current !== "coding") return;

      const lang = detectLanguageFromText(text);
      if (lang) {
        setCodeLanguage(lang);
        applyLanguageTemplate(lang, setCode);
      }

      setVerbalNotes((prev) => {
        const next = prev ? `${prev} ${text}` : text;
        verbalNotesRef.current = next;
        return next;
      });

      const shouldClarify =
        pendingClarificationRef.current ||
        (isCodingClarification(text) && !submittingRef.current);

      if (shouldClarify) {
        if (clarificationTimerRef.current) clearTimeout(clarificationTimerRef.current);
        const delay = pendingClarificationRef.current ? 250 : 900;
        clarificationTimerRef.current = setTimeout(() => {
          pendingClarificationRef.current = false;
          submitClarificationRef.current?.();
        }, delay);
      }
    },
    onAutoSubmit: handleAutoSubmit,
    silenceMs: 4000,
  });

  questionTypeRef.current = questionType;
  liveStateRef.current = liveState;
  verbalNotesRef.current = verbalNotes;
  conversationRef.current = conversation;

  const finishInterview = useCallback(
    async (early, reason, violationList, finalConversation) => {
      if (evaluating || report) return;

      cancelSpeech();
      stopListening();
      audioStreamRef.current?.getTracks().forEach((t) => t.stop());
      audioStreamRef.current = null;
      setMicStream(null);
      stopCamera();
      sessionStorage.removeItem("interviewRunning");
      clearVideoSession();

      setTerminatedEarly(early);
      setTerminateReason(reason || "");
      setPhase(PHASE.ENDED);
      setEvaluating(true);
      setLiveState(LIVE_STATE.IDLE);

      try {
        await exitFullscreen();
      } catch {
        /* ignore */
      }

      try {
        const result = await evaluateLiveInterview({
          email: localStorage.getItem("email"),
          company: resolvedCompany,
          role,
          durationMinutes: effectiveDuration,
          terminatedEarly: early,
          violations: violationList || [],
          conversation: finalConversation || conversation,
        });
        setReport(result);
      } catch {
        setFormError("Failed to generate report.");
      }
      setEvaluating(false);
      setTimeout(() => reportRef.current?.scrollIntoView({ behavior: "smooth" }), 200);
    },
    [conversation, company, customCompany, role, effectiveDuration, evaluating, report, cancelSpeech, stopListening, stopCamera, resolvedCompany]
  );

  const { warnings, maxWarnings, violations, lastWarning, resetProctoring } = useProctoring({
    enabled: phase === PHASE.LIVE,
    onTerminate: (type, message, violationList) => {
      finishInterview(true, message, violationList, conversation);
    },
  });

  useEffect(() => {
    if (!localStorage.getItem("token")) navigate("/login");
  }, [navigate]);

  useEffect(() => {
    if (phase !== PHASE.LIVE || timeLeft <= 0) return;
    const t = setTimeout(() => setTimeLeft((s) => s - 1), 1000);
    return () => clearTimeout(t);
  }, [phase, timeLeft]);

  useEffect(() => {
    if (phase === PHASE.LIVE && timeLeft === 0 && !finishedRef.current) {
      finishedRef.current = true;
      finishInterview(false, "Time expired", violations, conversation);
    }
  }, [phase, timeLeft, finishInterview, violations, conversation]);

  useEffect(() => {
    if (phase === PHASE.LIVE) {
      attachStream();
    }
  }, [phase, attachStream, cameraActive]);

  useEffect(() => {
    transcriptRef.current?.scrollTo({ top: transcriptRef.current.scrollHeight, behavior: "smooth" });
  }, [conversation]);

  const speakAndShow = async (text, convoUpdater) => {
    const cleaned = sanitizeSpeakText(text, candidateName);
    setLiveState(LIVE_STATE.AI_SPEAKING);
    setCurrentLine(cleaned);
    resetTranscript();
    if (convoUpdater) {
      const list = Array.isArray(convoUpdater)
        ? convoUpdater.map((m) =>
            m.role === "interviewer"
              ? { ...m, text: sanitizeSpeakText(m.text, candidateName) }
              : m
          )
        : convoUpdater;
      setConversation(list);
    }
    await speak(cleaned, candidateName);
    return cleaned;
  };

  const applyQuestionMeta = useCallback((res, { languageSwitchOnly = false } = {}) => {
    if (languageSwitchOnly && questionTypeRef.current === "coding") {
      const langFromSpeech = detectLanguageFromText(verbalNotesRef.current);
      const lang = langFromSpeech || res.codeLanguage || codeLanguage;
      if (lang) {
        setCodeLanguage(lang);
        applyLanguageTemplate(lang, setCode);
      }
      return;
    }

    const type = res.questionType === "coding" ? "coding" : "theory";
    const lang = res.codeLanguage || "python";
    setQuestionType(type);
    setCodeLanguage(lang);
    if (type === "coding") {
      resetTranscript();
      applyLanguageTemplate(lang, setCode);
    }
  }, [resetTranscript, codeLanguage]);

  const beginYourTurn = useCallback((type) => {
    setLiveState(LIVE_STATE.YOUR_TURN);
    if (type === "theory") {
      resetTranscript();
      setVerbalNotes("");
    }
    if (type === "coding") {
      resetTranscript();
      setVerbalNotes("");
    }
  }, [resetTranscript]);

  useEffect(() => {
    if (phase !== PHASE.LIVE || conversation.length === 0) return;

    writeSession(VIDEO_SESSION_KEY, {
      inProgress: true,
      company,
      customCompany,
      role,
      difficulty,
      duration,
      customDuration,
      conversation,
      timeLeft,
      questionType,
      codeLanguage,
      code,
      currentLine,
      effectiveDuration,
      resolvedCompany,
    });
    sessionStorage.setItem(VIDEO_SESSION_FLAG, "true");
  }, [
    phase,
    company,
    customCompany,
    role,
    difficulty,
    duration,
    customDuration,
    conversation,
    timeLeft,
    questionType,
    codeLanguage,
    code,
    currentLine,
    effectiveDuration,
    resolvedCompany,
  ]);

  const beginLiveSession = useCallback(async () => {
    if (liveStartedRef.current) return;
    liveStartedRef.current = true;
    setShowResumeBanner(false);

    if (conversation.length > 0 && timeLeft > 0) {
      setLiveState(LIVE_STATE.YOUR_TURN);
      return;
    }

    try {
      const res = await startLiveInterview({
        email: localStorage.getItem("email"),
        company: resolvedCompany,
        role: role.trim(),
        difficulty,
        durationMinutes: effectiveDuration,
        candidateName,
      });

      const opening = sanitizeSpeakText(
        res.message || "Welcome. Let's begin the interview.",
        candidateName
      );
      const initialConvo = [{ role: "interviewer", text: opening }];
      applyQuestionMeta(res);

      await speakAndShow(opening, initialConvo);
      beginYourTurn(res.questionType === "coding" ? "coding" : "theory");
    } catch {
      setFormError("Could not start live interview. Is the backend running?");
      liveStartedRef.current = false;
    }
  }, [resolvedCompany, role, difficulty, effectiveDuration, speak, applyQuestionMeta, beginYourTurn, conversation, timeLeft]);

  useEffect(() => {
    if (phase === PHASE.LIVE && !liveStartedRef.current) {
      beginLiveSession();
    }
  }, [phase, beginLiveSession]);

  const submitCodingClarification = useCallback(async () => {
    if (submittingRef.current || liveStateRef.current !== LIVE_STATE.YOUR_TURN) return;
    if (questionTypeRef.current !== "coding") return;

    const spoken = verbalNotesRef.current.trim();
    if (!spoken) return;

    if (clarificationTimerRef.current) {
      clearTimeout(clarificationTimerRef.current);
      clarificationTimerRef.current = null;
    }

    submittingRef.current = true;
    setFormError("");
    setLiveState(LIVE_STATE.PROCESSING);

    const candidateMsg = { role: "candidate", text: `[Coding — clarification] ${spoken}` };
    const updatedConvo = [...conversationRef.current, candidateMsg];
    setConversation(updatedConvo);

    try {
      const res = await sendLiveTurn({
        email: localStorage.getItem("email"),
        company: resolvedCompany,
        role: role.trim(),
        difficulty,
        durationMinutes: effectiveDuration,
        timeRemainingSeconds: timeLeft,
        candidateAnswer: candidateMsg.text,
        conversation: updatedConvo,
        candidateName,
      });

      const requestedLang = detectLanguageFromText(spoken);
      const reply = sanitizeSpeakText(
        res.message?.trim() ||
          (requestedLang
            ? `Sure — use ${requestedLang}. Take your time with the solution.`
            : "Sure, go ahead."),
        candidateName
      );
      const withReply = [...updatedConvo, { role: "interviewer", text: reply }];
      setConversation(withReply);
      setCurrentLine(reply);
      applyQuestionMeta(res, { languageSwitchOnly: true });

      setLiveState(LIVE_STATE.AI_SPEAKING);
      await speak(reply, candidateName);

      setVerbalNotes("");
      verbalNotesRef.current = "";
      resetTranscript();
      beginYourTurn("coding");
    } catch {
      const requestedLang = detectLanguageFromText(spoken);
      if (requestedLang) {
        setCodeLanguage(requestedLang);
        applyLanguageTemplate(requestedLang, setCode);
        const fallback = `Sure — use ${requestedLang}. Take your time with the solution.`;
        setConversation((prev) => [...prev, { role: "interviewer", text: fallback }]);
        setCurrentLine(fallback);
        setLiveState(LIVE_STATE.AI_SPEAKING);
        await speak(fallback, candidateName);
      } else {
        setFormError("Could not reach interviewer. Try again.");
      }
      beginYourTurn("coding");
    }
    submittingRef.current = false;
  }, [
    resolvedCompany,
    role,
    difficulty,
    effectiveDuration,
    timeLeft,
    speak,
    applyQuestionMeta,
    beginYourTurn,
    resetTranscript,
  ]);

  submitClarificationRef.current = submitCodingClarification;

  const handleDoneExplaining = useCallback(() => {
    if (questionTypeRef.current !== "coding" || liveStateRef.current !== LIVE_STATE.YOUR_TURN) return;

    const existing = verbalNotesRef.current.trim() || interimText.trim();
    if (existing) {
      submitCodingClarification();
      return;
    }

    pendingClarificationRef.current = true;
    forceSubmit();
  }, [interimText, submitCodingClarification, forceSubmit]);

  const submitAnswer = useCallback(async (answerOverride) => {
    if (submittingRef.current || liveStateRef.current !== LIVE_STATE.YOUR_TURN) return;

    const isCoding = questionTypeRef.current === "coding";
    const trimmed = isCoding ? code.trim() : (answerOverride || interimText || "").trim();
    const spoken = verbalNotes.trim() || interimText.trim();

    if (!trimmed && !isCoding) {
      setFormError("Speak louder — the mic is listening. Pause when done to auto-submit.");
      return;
    }
    if (isCoding && !trimmed) {
      setFormError("Write your code in the editor, then submit.");
      return;
    }

    submittingRef.current = true;
    setFormError("");
    setLiveState(LIVE_STATE.PROCESSING);

    const answerText = isCoding
      ? `Approach (spoken):\n${spoken || "(no verbal explanation)"}\n\nCode solution (${codeLanguage}):\n\`\`\`${codeLanguage}\n${trimmed}\n\`\`\``
      : trimmed;

    const candidateMsg = { role: "candidate", text: answerText };
    const updatedConvo = [...conversation, candidateMsg];
    setConversation(updatedConvo);
    resetTranscript();
    setVerbalNotes("");
    if (isCoding) setCode(trimmed);

    try {
      const res = await sendLiveTurn({
        email: localStorage.getItem("email"),
        company: resolvedCompany,
        role: role.trim(),
        difficulty,
        durationMinutes: effectiveDuration,
        timeRemainingSeconds: timeLeft,
        candidateAnswer: answerText,
        conversation: updatedConvo,
        candidateName,
      });

      const reply = sanitizeSpeakText(
        res.message || "Thank you. Let's move on.",
        candidateName
      );
      const withReply = [...updatedConvo, { role: "interviewer", text: reply }];
      setConversation(withReply);
      setCurrentLine(reply);
      applyQuestionMeta(res);

      setLiveState(LIVE_STATE.AI_SPEAKING);
      await speak(reply, candidateName);

      if (res.shouldEnd && timeLeft <= 60) {
        finishedRef.current = true;
        await finishInterview(false, "", violations, withReply);
        submittingRef.current = false;
        return;
      }

      beginYourTurn(res.questionType === "coding" ? "coding" : "theory");
    } catch {
      setFormError("Failed to get interviewer response. Try again.");
      beginYourTurn(questionTypeRef.current);
    }
    submittingRef.current = false;
  }, [
    code,
    codeLanguage,
    interimText,
    verbalNotes,
    conversation,
    resolvedCompany,
    role,
    difficulty,
    effectiveDuration,
    timeLeft,
    violations,
    speak,
    resetTranscript,
    applyQuestionMeta,
    beginYourTurn,
    finishInterview,
  ]);

  submitAnswerRef.current = submitAnswer;

  const replayCurrent = async () => {
    if (!currentLine || isSpeaking) return;
    setLiveState(LIVE_STATE.AI_SPEAKING);
    resetTranscript();
    await speak(currentLine, candidateName);
    beginYourTurn(questionTypeRef.current);
  };

  const goToReady = () => {
    if (!resolvedCompany) {
      setFormError("Please select or enter a company.");
      return;
    }
    if (!role.trim()) {
      setFormError("Please enter the job role.");
      return;
    }
    setFormError("");
    setTimeLeft(effectiveDuration * 60);
    setPhase(PHASE.READY);
  };

  const beginInterview = async () => {
    try {
      const combined = await navigator.mediaDevices.getUserMedia({
        video: {
          facingMode: "user",
          width: { ideal: 1280 },
          height: { ideal: 720 },
        },
        // echoCancellation:true often ducks/mutes speaker audio on Windows while mic is open
        audio: {
          echoCancellation: false,
          noiseSuppression: false,
          autoGainControl: true,
        },
      });

      audioStreamRef.current = combined;
      setMicStream(new MediaStream(combined.getAudioTracks()));

      const camOk = await startCamera(combined);
      if (!camOk) {
        combined.getTracks().forEach((t) => t.stop());
        audioStreamRef.current = null;
        setMicStream(null);
        return;
      }
    } catch {
      setFormError("Camera and microphone access required. Allow both in browser settings.");
      return;
    }

    try {
      await requestFullscreen(containerRef.current);
    } catch {
      setFormError("Fullscreen is required.");
      audioStreamRef.current?.getTracks().forEach((t) => t.stop());
      audioStreamRef.current = null;
      setMicStream(null);
      stopCamera();
      return;
    }

    // Unlock speakers AFTER camera/fullscreen so interviewer audio is allowed to play
    await unlockSpeech();

    resetProctoring();
    finishedRef.current = false;
    if (!conversation.length) {
      liveStartedRef.current = false;
      setConversation([]);
      resetTranscript();
      setCode("");
      setQuestionType("theory");
      setCurrentLine("");
    }
    sessionStorage.setItem(VIDEO_SESSION_FLAG, "true");
    setPhase(PHASE.LIVE);
  };

  const endEarly = async () => {
    cancelSpeech();
    const closing = "Thank you for your time today. This concludes our interview.";
    await speak(closing, candidateName);
    finishInterview(false, "", violations, [
      ...conversation,
      { role: "interviewer", text: closing },
    ]);
  };

  const resetAll = async () => {
    cancelSpeech();
    stopListening();
    audioStreamRef.current?.getTracks().forEach((t) => t.stop());
    audioStreamRef.current = null;
    setMicStream(null);
    stopCamera();
    await exitFullscreen().catch(() => {});
    clearVideoSession();
    resetProctoring();
    liveStartedRef.current = false;
    finishedRef.current = false;
    setPhase(PHASE.SETUP);
    setConversation([]);
    setReport("");
    setEvaluating(false);
    setTerminatedEarly(false);
    setTerminateReason("");
    setFormError("");
    setLiveState(LIVE_STATE.IDLE);
  };

  const formatTime = (s) =>
    `${Math.floor(s / 60)}:${String(s % 60).padStart(2, "0")}`;

  const elapsedPct =
    effectiveDuration > 0
      ? ((effectiveDuration * 60 - timeLeft) / (effectiveDuration * 60)) * 100
      : 0;

  const isBusy =
    isSpeaking || liveState === LIVE_STATE.AI_SPEAKING || liveState === LIVE_STATE.PROCESSING;
  const yourTurn = liveState === LIVE_STATE.YOUR_TURN;
  const micLive = phase === PHASE.LIVE && !!micStream;

  if (planLoading && phase !== PHASE.LIVE) {
    return (
      <AppLayout>
        <FeaturePageGate
          allowed={false}
          featureKey="videoInterview"
          loading
        />
      </AppLayout>
    );
  }

  if (!can("videoInterview") && phase !== PHASE.LIVE) {
    return (
      <AppLayout>
        <FeaturePageGate
          allowed={false}
          featureKey="videoInterview"
        />
      </AppLayout>
    );
  }

  const shell = (content) =>
    phase === PHASE.LIVE ? (
      content
    ) : (
      <AppLayout wide>{content}</AppLayout>
    );

  return shell(
    <div className="vi-root" ref={containerRef}>
      {phase === PHASE.SETUP && (
        <div className="vi-setup">
          <div className="vi-setup-header">
            <span className="vi-badge"><Video size={14} /> {BRAND_NAME}</span>
            <h1>{BRAND_TAGLINE}</h1>
            <p>
              A live conversation — the AI interviewer speaks, listens to your answers,
              asks follow-ups, and adapts like a real hiring manager. Runs for your full chosen duration.
            </p>
          </div>

          <div className="vi-rules-grid">
            <div className="vi-rule-card"><Maximize size={22} /><strong>Fullscreen</strong><span>Required throughout</span></div>
            <div className="vi-rule-card"><MessageSquare size={22} /><strong>Live dialogue</strong><span>AI reacts to what you say</span></div>
            <div className="vi-rule-card"><Mic size={22} /><strong>Voice answers</strong><span>Speak naturally — mic listens</span></div>
            <div className="vi-rule-card"><Code2 size={22} /><strong>Coding rounds</strong><span>Editor appears only for code</span></div>
            <div className="vi-rule-card"><Clock size={22} /><strong>Timed session</strong><span>You choose how long</span></div>
          </div>

          {showResumeBanner && (
            <div className="vi-alert warning">
              <AlertTriangle size={18} />
              You have an unfinished interview saved ({formatTime(timeLeft)} left). Continue on the ready screen or discard to start fresh.
            </div>
          )}

          {formError && <div className="vi-alert error"><AlertTriangle size={18} />{formError}</div>}

          <div className="vi-setup-form">
            <div className="vi-form-row">
              <div className="form-group">
                <label className="form-label"><Building2 size={14} /> Company</label>
                <select value={company} onChange={(e) => setCompany(e.target.value)}>
                  {COMPANIES.map((c) => <option key={c} value={c}>{c}</option>)}
                </select>
              </div>
              {company === "Other" && (
                <div className="form-group">
                  <label className="form-label">Company name</label>
                  <input value={customCompany} onChange={(e) => setCustomCompany(e.target.value)} placeholder="Company" />
                </div>
              )}
              <div className="form-group">
                <label className="form-label"><Briefcase size={14} /> Job role</label>
                <input value={role} onChange={(e) => setRole(e.target.value)} placeholder="e.g. SDE, Backend Engineer" />
              </div>
            </div>

            <div className="vi-form-row">
              <div className="form-group">
                <label className="form-label">Difficulty</label>
                <select value={difficulty} onChange={(e) => setDifficulty(e.target.value)}>
                  <option>Easy</option><option>Medium</option><option>Hard</option>
                </select>
              </div>
              <div className="form-group vi-duration-group">
                <label className="form-label"><Clock size={14} /> Interview duration (minutes)</label>
                <div className="vi-duration-options">
                  {DURATION_PRESETS.map((m) => (
                    <button
                      key={m}
                      type="button"
                      className={`vi-duration-btn${duration === m && !customDuration ? " active" : ""}`}
                      onClick={() => { setDuration(m); setCustomDuration(""); }}
                    >
                      <strong>{m} min</strong>
                      <span>Live session</span>
                    </button>
                  ))}
                </div>
                <input
                  type="number"
                  min={5}
                  max={120}
                  placeholder="Or enter custom minutes (5–120)"
                  value={customDuration}
                  onChange={(e) => setCustomDuration(e.target.value)}
                  style={{ marginTop: "0.75rem" }}
                />
              </div>
            </div>

            <button type="button" className="vi-primary-btn" onClick={goToReady}>
              <Sparkles size={18} /> Continue to pre-interview check
            </button>
            {showResumeBanner && (
              <button
                type="button"
                className="vi-ghost-btn"
                style={{ marginTop: "0.75rem" }}
                onClick={() => {
                  clearVideoSession();
                  setShowResumeBanner(false);
                  setConversation([]);
                  setTimeLeft(0);
                  setCurrentLine("");
                  setPhase(PHASE.SETUP);
                }}
              >
                Discard saved interview
              </button>
            )}
          </div>
        </div>
      )}

      {phase === PHASE.READY && (
        <div className="vi-ready">
          <div className="vi-ready-card">
            <Shield size={40} className="vi-ready-icon" />
            <h2>Pre-Interview Check</h2>
            <p className="vi-ready-sub">{resolvedCompany} · {role} · {effectiveDuration} min · {difficulty}</p>
            <ul className="vi-checklist">
              <li><CheckCircle2 size={18} /> Live AI conversation for {effectiveDuration} minutes</li>
              <li><CheckCircle2 size={18} /> Theory questions — speak your answer (no typing)</li>
              <li><CheckCircle2 size={18} /> Coding questions — code editor appears automatically</li>
              <li><CheckCircle2 size={18} /> Camera + microphone required</li>
              <li><CheckCircle2 size={18} /> Turn speaker volume up — interviewer talks aloud</li>
              <li><CheckCircle2 size={18} /> Fullscreen + tab focus (leave interview ends session)</li>
              <li><AlertTriangle size={18} className="warn" /> Max {maxWarnings} tab/focus warnings</li>
            </ul>
            {formError && <div className="vi-alert error">{formError}</div>}
            <div className="vi-ready-actions">
              <button type="button" className="vi-ghost-btn" onClick={() => setPhase(PHASE.SETUP)}>Back</button>
              <button type="button" className="vi-primary-btn" onClick={beginInterview}>
                <Maximize size={18} /> Enter fullscreen &amp; start
              </button>
            </div>
          </div>
        </div>
      )}

      {phase === PHASE.LIVE && (
        <div className="vi-live">
          <header className="vi-live-header">
            <div className="vi-live-brand">
              <Video size={18} /><span>{resolvedCompany}</span><span className="vi-dot">·</span><span>{role}</span>
            </div>
            <div className="vi-live-status">
              <span className="vi-recording"><span className="vi-rec-dot" />LIVE</span>
              <span className={`vi-timer${timeLeft <= 120 ? " danger" : ""}`}>
                <Clock size={16} />{formatTime(timeLeft)} left
              </span>
              <span className="vi-warnings"><Shield size={14} />Warnings: {warnings}/{maxWarnings}</span>
              <span className={`vi-mic-badge${micLive ? " on" : ""}`}>
                <Mic size={14} />{micLive ? "Mic on" : "Mic unavailable"}
              </span>
            </div>
          </header>

          {lastWarning && warnings < maxWarnings && (
            <div className="vi-warning-banner">
              <AlertTriangle size={18} />Warning {warnings}/{maxWarnings}: {lastWarning}
            </div>
          )}

          {formError && (
            <div className="vi-warning-banner" style={{ background: "rgba(239,68,68,0.15)", color: "#fca5a5" }}>
              {formError}
            </div>
          )}

          <div className="vi-live-body">
            <aside className="vi-video-panel">
              <div className="vi-interviewer-panel">
                <div className={`vi-interviewer-avatar${isBusy ? " speaking" : ""}`}>
                  <UserRound size={32} />
                  {isBusy && <div className="vi-sound-waves"><span /><span /><span /><span /></div>}
                </div>
                <div className="vi-interviewer-info">
                  <strong>AI Interviewer</strong>
                  <span className={isBusy ? "vi-status-speaking" : yourTurn ? "vi-status-listening" : "vi-status-wait"}>
                    {liveState === LIVE_STATE.PROCESSING
                      ? "Thinking..."
                      : isBusy
                        ? "Speaking..."
                        : yourTurn
                          ? "Listening to you"
                          : "Please wait"}
                  </span>
                </div>
                <button type="button" className="vi-replay-btn" onClick={replayCurrent} disabled={!currentLine || isBusy}>
                  <Volume2 size={14} /> Replay last
                </button>
              </div>

              <div className="vi-video-wrap">
                <video ref={videoRef} autoPlay playsInline muted className="vi-video" />
                {!cameraActive && <div className="vi-video-placeholder">Starting camera...</div>}
              </div>
              <div className="vi-video-label">You — on camera</div>
              <div className="vi-progress-wrap">
                <div className="vi-progress-bar">
                  <div className="vi-progress-fill" style={{ width: `${elapsedPct}%` }} />
                </div>
                <span>{formatTime(effectiveDuration * 60 - timeLeft)} elapsed · {effectiveDuration} min session</span>
              </div>
            </aside>

            <main className={`vi-question-panel${questionType === "coding" ? " vi-question-panel--coding" : ""}`}>
              <div className={`vi-question-card${questionType === "coding" ? " vi-question-card--coding" : ""}`}>
                {yourTurn && questionType === "theory" && (
                  <div className="vi-your-turn">
                    <Mic size={16} />
                    {isTranscribing
                      ? "Understanding your answer…"
                      : isRecording
                        ? "Hearing you — keep speaking…"
                        : "Speak your answer — pauses auto-submit"}
                  </div>
                )}
                {yourTurn && questionType === "coding" && (
                  <div className="vi-your-turn vi-coding-turn">
                    <Code2 size={16} />
                    Explain your approach out loud, then code below — mic is listening
                  </div>
                )}

                {liveState === LIVE_STATE.PROCESSING && (
                  <div className="vi-processing">
                    <Loader2 size={20} className="vi-spin" />
                    Interviewer is considering your answer...
                  </div>
                )}

                <h3>{isBusy ? "Listen to the interviewer" : "Live interview"}</h3>
                <p className={`vi-question-text vi-current-line${isBusy ? " dimmed" : ""}`}>
                  {currentLine || "Starting interview..."}
                </p>

                <div className={`vi-transcript${questionType === "coding" ? " vi-transcript-compact" : ""}`} ref={transcriptRef}>
                  <h4>Conversation</h4>
                  {conversation.map((msg, i) => (
                    <div key={i} className={`vi-transcript-msg ${msg.role}`}>
                      <strong>{msg.role === "interviewer" ? "Interviewer" : "You"}</strong>
                      <p>{msg.text}</p>
                    </div>
                  ))}
                </div>

                {questionType === "theory" && (
                  <div className="vi-voice-live">
                    <div className={`vi-voice-indicator${micLive ? " active" : ""}`}>
                      <span className="vi-voice-pulse" />
                      <Mic size={20} />
                      <span>
                        {isRecording ? "● Recording" : micLive ? "Microphone on" : "Microphone unavailable"}
                      </span>
                    </div>
                    {yourTurn && (
                      <div className="vi-volume-meter" aria-hidden>
                        <div
                          className="vi-volume-fill"
                          style={{ width: `${Math.min(100, volumeLevel * 4)}%` }}
                        />
                      </div>
                    )}
                    {yourTurn ? (
                      <div className="vi-voice-transcript">
                        {isTranscribing ? (
                          <span className="vi-voice-hint">Processing your speech with AI…</span>
                        ) : interimText ? (
                          interimText
                        ) : isRecording ? (
                          <span className="vi-voice-hint vi-voice-recording">● Recording your voice…</span>
                        ) : (
                          <span className="vi-voice-hint">
                            Speak clearly into your mic or headset. Pause ~4 seconds when done.
                          </span>
                        )}
                      </div>
                    ) : (
                      <p className="vi-voice-hint vi-voice-wait">
                        {liveState === LIVE_STATE.PROCESSING
                          ? "Mic stays on — interviewer is reviewing your answer"
                          : "Mic stays on — listen to the interviewer"}
                      </p>
                    )}
                    {voiceError && (
                      <p className="vi-voice-unsupported">{voiceError}</p>
                    )}
                  </div>
                )}

                {questionType === "coding" && yourTurn && (
                  <div className="vi-voice-live vi-voice-coding">
                    <div className={`vi-voice-indicator${micLive ? " active" : ""}`}>
                      <span className="vi-voice-pulse" />
                      <Mic size={18} />
                      <span>
                        {isRecording ? "● Recording your explanation" : micLive ? "Mic on — explain your approach" : "Mic unavailable"}
                      </span>
                    </div>
                    <div className="vi-volume-meter" aria-hidden>
                      <div
                        className="vi-volume-fill"
                        style={{ width: `${Math.min(100, volumeLevel * 4)}%` }}
                      />
                    </div>
                    {(verbalNotes || interimText) && (
                      <p className="vi-verbal-notes">
                        <strong>What we heard:</strong> {verbalNotes || interimText}
                      </p>
                    )}
                    {isTranscribing && (
                      <p className="vi-voice-hint">Processing speech…</p>
                    )}
                    {voiceError && <p className="vi-voice-unsupported">{voiceError}</p>}
                  </div>
                )}

                {questionType === "coding" && yourTurn && (
                  <div className="vi-code-panel">
                    <div className="vi-code-header">
                      <Code2 size={16} />
                      <span>Code editor — {codeLanguage}</span>
                    </div>
                    <div className="vi-code-editor-wrap">
                      <Editor
                        height="38vh"
                        language={MONACO_LANG[codeLanguage] || "python"}
                        theme={editorTheme}
                        value={code}
                        onChange={(v) => setCode(v || "")}
                        options={{
                          minimap: { enabled: false },
                          fontSize: 14,
                          scrollBeyondLastLine: false,
                          wordWrap: "on",
                        }}
                      />
                    </div>
                  </div>
                )}

                <div className="vi-action-row vi-action-sticky">
                  {questionType === "coding" && yourTurn && (
                    <button
                      type="button"
                      className="vi-ghost-btn"
                      onClick={handleDoneExplaining}
                      disabled={isBusy || isTranscribing}
                    >
                      <Mic size={18} /> Done explaining
                    </button>
                  )}
                  {questionType === "theory" && yourTurn && (
                    <button
                      type="button"
                      className="vi-primary-btn vi-done-btn"
                      onClick={forceSubmit}
                      disabled={isBusy || isTranscribing}
                    >
                      <Send size={18} /> Done speaking
                    </button>
                  )}
                  {questionType === "coding" && (
                    <button
                      type="button"
                      className="vi-primary-btn vi-done-btn"
                      onClick={() => submitAnswer()}
                      disabled={!yourTurn || isBusy || !code.trim()}
                    >
                      <Send size={18} /> Submit code
                    </button>
                  )}
                  <button type="button" className="vi-ghost-btn" onClick={endEarly} disabled={isBusy}>
                    End interview
                  </button>
                </div>
              </div>
            </main>
          </div>
        </div>
      )}

      {phase === PHASE.ENDED && (
        <div className="vi-ended">
          {terminatedEarly && (
            <div className="vi-terminated-banner">
              <XCircle size={24} />
              <div><strong>Interview terminated</strong><p>{terminateReason}</p></div>
            </div>
          )}
          {evaluating && (
            <div className="vi-evaluating">
              <div className="loader" />
              <h2>Generating your report...</h2>
              <p>Analyzing the full conversation transcript.</p>
            </div>
          )}
          <div ref={reportRef}>
            {report && (
              <>
                <AIReport content={report} type="interview" />
                <div className="vi-ended-actions">
                  <button type="button" className="vi-primary-btn" onClick={resetAll}>New interview</button>
                  <button type="button" className="vi-ghost-btn" onClick={() => navigate("/dashboard")}>Dashboard</button>
                </div>
              </>
            )}
          </div>
        </div>
      )}
    </div>
  );
}

export default VideoInterview;
