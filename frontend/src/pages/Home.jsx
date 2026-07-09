import AppLayout from "../components/AppLayout";
import AIReport from "../components/AIReport";
import { BRAND_NAME, BRAND_DESCRIPTION } from "../config/brand";
import { authFetch, readApiResponse } from "../services/api";
import { useNavigate } from "react-router-dom";
import { useState, useEffect, useRef } from "react";
import {
  AlertTriangle,
  Clock,
  Mic,
  MicOff,
  Sparkles,
  ChevronLeft,
  ChevronRight,
  SkipForward,
  Send
} from "lucide-react";
import {
  clearSessionStorage,
  hydrateSession,
  writeSession,
} from "../utils/interviewSession";

const TEXT_SESSION_KEY = "textInterviewSession";
const TEXT_SESSION_FLAG = "textInterviewRunning";

const savedTextSession = hydrateSession({
  sessionKey: TEXT_SESSION_KEY,
  flagKey: TEXT_SESSION_FLAG,
  isValid: (data) => Array.isArray(data.questionList) && data.questionList.length > 0 && !data.submitted,
});

function Home() {
  const listeningRef = useRef(false);
  const [questionCount, setQuestionCount] = useState(savedTextSession?.questionCount ?? "");
  const [submitted, setSubmitted] = useState(savedTextSession?.submitted ?? false);
  const [isListening, setIsListening] = useState(false);
  const recognitionRef = useRef(null);
  const reportRef = useRef(null);
  const [evaluating, setEvaluating] = useState(savedTextSession?.evaluating ?? false);
  const [answer, setAnswer] = useState(savedTextSession?.answer ?? "");
  const [answers, setAnswers] = useState(savedTextSession?.answers ?? []);
  const [difficulty, setDifficulty] = useState(savedTextSession?.difficulty ?? "Easy");
  const navigate = useNavigate();
  const [role, setRole] = useState(savedTextSession?.role ?? "");
  const [loading, setLoading] = useState(false);
  const [questionList, setQuestionList] = useState(savedTextSession?.questionList ?? []);
  const [currentQuestion, setCurrentQuestion] = useState(savedTextSession?.currentQuestion ?? 0);
  const [timeLeft, setTimeLeft] = useState(savedTextSession?.timeLeft ?? 300);
  const [report, setReport] = useState(savedTextSession?.report ?? "");
  const [formError, setFormError] = useState("");

  useEffect(() => {
    const token = localStorage.getItem("token");
    if (!token) navigate("/");
  }, []);

  useEffect(() => {
    if (questionList.length === 0 || submitted || evaluating) return;
    if (timeLeft <= 0) {
      submitInterview();
      return;
    }
    const timer = setTimeout(() => setTimeLeft((prev) => prev - 1), 1000);
    return () => clearTimeout(timer);
  }, [timeLeft, questionList, submitted, evaluating]);

  useEffect(() => {
    const handleBeforeUnload = (e) => {
      if (questionList.length > 0 && !submitted) {
        e.preventDefault();
        e.returnValue = "";
      }
    };
    window.addEventListener("beforeunload", handleBeforeUnload);
    return () => window.removeEventListener("beforeunload", handleBeforeUnload);
  }, [questionList, submitted]);

  useEffect(() => {
    if (!questionList.length) {
      if (!submitted) clearSessionStorage(TEXT_SESSION_KEY, TEXT_SESSION_FLAG);
      return;
    }

    writeSession(TEXT_SESSION_KEY, {
      role,
      difficulty,
      questionCount,
      questionList,
      currentQuestion,
      answers,
      answer,
      timeLeft,
      submitted,
      evaluating,
      report,
    });

    if (!submitted) {
      sessionStorage.setItem(TEXT_SESSION_FLAG, "true");
    } else {
      sessionStorage.removeItem(TEXT_SESSION_FLAG);
    }
  }, [
    role,
    difficulty,
    questionCount,
    questionList,
    currentQuestion,
    answers,
    answer,
    timeLeft,
    submitted,
    evaluating,
    report,
  ]);

  const generateQuestions = async () => {
    setReport("");
    setSubmitted(false);
    setAnswer("");
    setAnswers([]);
    setFormError("");

    if (!role.trim()) {
      setFormError("Please enter a target role.");
      return;
    }
    if (!questionCount || questionCount < 1) {
      setFormError("Please enter the number of questions (at least 1).");
      return;
    }

    setLoading(true);
    try {
      const response = await authFetch("/api/ai/generate", {
        method: "POST",
        body: JSON.stringify({
          email: localStorage.getItem("email"),
          role,
          difficulty,
          questionCount: Number(questionCount),
        }),
      });

      const data = await readApiResponse(response);
      if (!response.ok) {
        setFormError(data || "Failed to generate questions. Please try again.");
        setLoading(false);
        return;
      }

      const list = data.split("\n").filter((q) => q.trim() !== "");
      if (list.length === 0) {
        setFormError("No questions returned. Check your Gemini API key and try again.");
        setLoading(false);
        return;
      }

      setQuestionList(list);
      sessionStorage.setItem(TEXT_SESSION_FLAG, "true");
      setCurrentQuestion(0);
      setTimeLeft(Number(questionCount) * 360);
    } catch (error) {
      console.error(error);
      setFormError(
        error.message === "Unauthorized"
          ? "Session expired. Please log in again."
          : "Failed to generate questions. Is the backend running on port 8080?"
      );
    }
    setLoading(false);
  };

  const nextQuestion = () => {
    const updatedAnswers = [...answers];
    updatedAnswers[currentQuestion] = answer;
    setAnswers(updatedAnswers);
    setAnswer("");
    if (currentQuestion < questionList.length - 1) {
      const next = currentQuestion + 1;
      setCurrentQuestion(next);
      setAnswer(updatedAnswers[next] || "");
    }
  };

  const skipQuestion = () => nextQuestion();

  const previousQuestion = () => {
    if (currentQuestion > 0) {
      const updatedAnswers = [...answers];
      updatedAnswers[currentQuestion] = answer;
      setAnswers(updatedAnswers);
      const prev = currentQuestion - 1;
      setCurrentQuestion(prev);
      setAnswer(updatedAnswers[prev] || "");
    }
  };

  const submitInterview = async () => {
    setTimeLeft(0);
    if (recognitionRef.current) {
      listeningRef.current = false;
      recognitionRef.current.stop();
      setIsListening(false);
    }
    if (submitted) return;

    const updatedAnswers = [...answers];
    updatedAnswers[currentQuestion] = answer;
    setAnswers(updatedAnswers);
    setReport("");
    setEvaluating(true);
    setSubmitted(true);

    setTimeout(() => {
      reportRef.current?.scrollIntoView({ behavior: "smooth" });
    }, 100);

    try {
      const response = await authFetch("/api/ai/evaluate", {
        method: "POST",
        body: JSON.stringify({
          email: localStorage.getItem("email"),
          role,
          questions: questionList,
          answers: updatedAnswers,
        }),
      });
      const data = await readApiResponse(response);
      if (!response.ok) {
        setFormError(data || "Evaluation failed. Please try again.");
      } else {
        setReport(data);
        sessionStorage.removeItem(TEXT_SESSION_FLAG);
      }
    } catch (error) {
      console.error(error);
      setFormError("Evaluation failed. Please try again.");
    }
    setEvaluating(false);
  };

  const toggleMic = () => {
    if (!window.webkitSpeechRecognition) return;

    if (isListening) {
      listeningRef.current = false;
      recognitionRef.current.stop();
      setIsListening(false);
      return;
    }

    const recognition = new window.webkitSpeechRecognition();
    recognition.continuous = true;
    recognition.onresult = (event) => {
      let text = "";
      for (let i = 0; i < event.results.length; i++) {
        text += event.results[i][0].transcript;
      }
      setAnswer(text);
    };
    recognition.onend = () => {
      if (listeningRef.current) {
        recognition.start();
      } else {
        setIsListening(false);
      }
    };
    recognitionRef.current = recognition;
    recognition.start();
    listeningRef.current = true;
    setIsListening(true);
  };

  const clearInterview = () => {
    if (recognitionRef.current) {
      listeningRef.current = false;
      recognitionRef.current.stop();
    }
    clearSessionStorage(TEXT_SESSION_KEY, TEXT_SESSION_FLAG);
    setIsListening(false);
    setQuestionList([]);
    setCurrentQuestion(0);
    setTimeLeft(0);
    setRole("");
    setQuestionCount("");
    setAnswer("");
    setAnswers([]);
    setReport("");
    setSubmitted(false);
    setEvaluating(false);
    setFormError("");
  };

  const progress = questionList.length > 0
    ? ((currentQuestion + 1) / questionList.length) * 100
    : 0;

  const interviewActive = questionList.length > 0 && !submitted;

  return (
    <AppLayout>
      {interviewActive && (
        <div className="alert alert-warning">
          <AlertTriangle size={18} />
          Interview in progress — your answers are saved if you leave and come back.
        </div>
      )}

      <div className="page-header">
        <span className="page-badge">
          <Sparkles size={12} />
          {BRAND_NAME}
        </span>
        <h1>Text Practice</h1>
        <p>{BRAND_DESCRIPTION}</p>
      </div>

      {formError && (
        <div className="alert alert-error">
          <AlertTriangle size={18} />
          {formError}
        </div>
      )}

      {!interviewActive && !report && (
        <div className="setup-card">
          <div className="form-row">
            <div className="form-group">
              <label className="form-label" htmlFor="role">Target Role</label>
              <input
                id="role"
                type="text"
                placeholder="e.g. Frontend Developer"
                value={role}
                onChange={(e) => setRole(e.target.value)}
              />
            </div>
            <div className="form-group">
              <label className="form-label" htmlFor="difficulty">Difficulty</label>
              <select
                id="difficulty"
                value={difficulty}
                onChange={(e) => setDifficulty(e.target.value)}
              >
                <option>Easy</option>
                <option>Medium</option>
                <option>Hard</option>
              </select>
            </div>
            <div className="form-group">
              <label className="form-label" htmlFor="count">Number of Questions</label>
              <input
                id="count"
                type="number"
                min="1"
                max="20"
                value={questionCount}
                onChange={(e) => setQuestionCount(e.target.value)}
                placeholder="e.g. 5"
              />
            </div>
          </div>

          <div className="button-group">
            <button onClick={generateQuestions} disabled={loading}>
              <Sparkles size={18} />
              {loading ? "Generating..." : "Start Interview"}
            </button>
          </div>
        </div>
      )}

      {interviewActive && (
        <div className="question-box">
          <div className="progress-bar">
            <div className="progress-fill" style={{ width: `${progress}%` }} />
          </div>

          <div className="question-card">
            <div className="question-header">
              <h3>Question {currentQuestion + 1} of {questionList.length}</h3>
              <div className={timeLeft <= 60 ? "timer-danger" : "timer"}>
                <Clock size={18} />
                {Math.floor(timeLeft / 60)}:{String(timeLeft % 60).padStart(2, "0")}
              </div>
            </div>

            <p className="question-text">{questionList[currentQuestion]}</p>

            <div className="form-group">
              <label className="form-label">Your Answer</label>
              <textarea
                className="answer-box"
                placeholder="Type your answer here, or use the microphone..."
                value={answer}
                onChange={(e) => setAnswer(e.target.value)}
              />
            </div>

            <button
              type="button"
              className={`btn-mic${isListening ? " active" : ""}`}
              onClick={toggleMic}
            >
              {isListening ? <MicOff size={18} /> : <Mic size={18} />}
              {isListening ? "Stop Recording" : "Voice Input"}
            </button>

            <div className="question-buttons">
              <button
                type="button"
                className="btn-secondary"
                onClick={previousQuestion}
                disabled={currentQuestion === 0}
              >
                <ChevronLeft size={18} />
                Previous
              </button>

              {currentQuestion < questionList.length - 1 ? (
                <>
                  <button type="button" className="btn-ghost" onClick={skipQuestion}>
                    <SkipForward size={18} />
                    Skip
                  </button>
                  <button type="button" onClick={nextQuestion}>
                    Next
                    <ChevronRight size={18} />
                  </button>
                </>
              ) : (
                <button type="button" className="btn-danger" onClick={submitInterview}>
                  <Send size={18} />
                  Submit Interview
                </button>
              )}
            </div>
          </div>

          <div className="button-group" style={{ marginTop: "1rem" }}>
            <button type="button" className="btn-ghost" onClick={clearInterview}>
              End &amp; Clear Interview
            </button>
          </div>
        </div>
      )}

      <div ref={reportRef}>
        {evaluating && (
          <div className="question-card evaluating-card">
            <h2>AI is evaluating your interview</h2>
            <p>Analyzing your answers and generating a detailed report...</p>
            <div className="loader" />
          </div>
        )}

        {report && (
          <div style={{ marginTop: "1.5rem" }}>
            <AIReport content={report} type="interview" />
            <div className="button-group" style={{ marginTop: "1.25rem" }}>
              <button type="button" onClick={clearInterview}>
                Start New Interview
              </button>
            </div>
          </div>
        )}
      </div>
    </AppLayout>
  );
}

export default Home;
