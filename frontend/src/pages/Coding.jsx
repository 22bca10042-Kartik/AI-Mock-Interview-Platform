import { useState, useEffect, useRef } from "react";
import Editor from "@monaco-editor/react";
import {
  Code2,
  Sparkles,
  ChevronLeft,
  ChevronRight,
  SkipForward,
  Send,
  Play,
  CheckCircle2,
  XCircle,
  AlertTriangle,
  RotateCcw
} from "lucide-react";
import AppLayout from "../components/AppLayout";
import AIReport from "../components/AIReport";
import { FeaturePageGate } from "../components/FeatureLock";
import { usePlanAccess } from "../hooks/usePlanAccess";
import { authFetch, readApiResponse } from "../services/api";
import {
  isLabelText,
  labelTextError,
  sanitizeLabelInput,
} from "../utils/interviewInput";
import {
  COMPANIES,
  FREE_CODING_MAX_QUESTIONS,
  isTopTierCompany,
} from "../config/companies";
import { useNavigate } from "react-router-dom";
import { useTheme } from "../context/ThemeContext";
import {
  clearSessionStorage,
  hydrateSession,
  writeSession,
} from "../utils/interviewSession";

const CODING_SESSION_KEY = "codingInterviewSession";
const CODING_SESSION_FLAG = "codingRunning";

const savedCodingSession = hydrateSession({
  sessionKey: CODING_SESSION_KEY,
  flagKey: CODING_SESSION_FLAG,
  isValid: (data) => Array.isArray(data.questions) && data.questions.length > 0 && !data.submitted,
});

const LANGUAGES = [
  { id: "javascript", label: "JavaScript", monaco: "javascript" },
  { id: "python", label: "Python", monaco: "python" },
  { id: "java", label: "Java", monaco: "java" },
  { id: "cpp", label: "C++", monaco: "cpp" },
  { id: "c", label: "C", monaco: "c" }
];

const CODE_TEMPLATES = {
  javascript: `function solve(input) {\n  // Write your solution here\n  \n}\n`,
  python: `def solve(input_data):\n    # Write your solution here\n    pass\n`,
  java: `class Solution {\n    public static Object solve(String input) {\n        // Write your solution here\n        return null;\n    }\n}\n`,
  cpp: `#include <bits/stdc++.h>\nusing namespace std;\n\nint main() {\n    // Write your solution here\n    return 0;\n}\n`,
  c: `#include <stdio.h>\n\nint main() {\n    // Write your solution here\n    return 0;\n}\n`
};

function ProblemView({ problem }) {
  if (!problem) return null;
  return (
    <div className="problem-view">
      <h2 className="problem-title">{problem.title}</h2>
      <p className="problem-statement">{problem.statement}</p>

      {problem.examples?.length > 0 && (
        <div className="problem-section">
          <h3>Examples</h3>
          {problem.examples.map((ex, i) => (
            <div key={i} className="example-card">
              <div className="example-row">
                <span className="example-label">Input:</span>
                <span className="example-value">{ex.input}</span>
              </div>
              <div className="example-row">
                <span className="example-label">Output:</span>
                <span className="example-value">{ex.output}</span>
              </div>
              {ex.explanation && (
                <div className="example-row">
                  <span className="example-label">Explanation:</span>
                  <span>{ex.explanation}</span>
                </div>
              )}
            </div>
          ))}
        </div>
      )}

      {problem.constraints?.length > 0 && (
        <div className="problem-section">
          <h3>Constraints</h3>
          <ul className="constraint-list">
            {problem.constraints.map((c, i) => (
              <li key={i}>{c}</li>
            ))}
          </ul>
        </div>
      )}
    </div>
  );
}

function TestResults({ results, running }) {
  if (running) {
    return (
      <div className="test-results-panel">
        <div className="test-running">
          <div className="loader" style={{ width: 20, height: 20, margin: 0 }} />
          Running test cases...
        </div>
      </div>
    );
  }
  if (!results || results.length === 0) return null;

  const passed = results.filter((r) => r.passed).length;

  return (
    <div className="test-results-panel">
      <div className="test-results-header">
        <span>Test Results</span>
        <span className={`test-score ${passed === results.length ? "all-pass" : ""}`}>
          {passed}/{results.length} passed
        </span>
      </div>
      {results.map((tc) => (
        <div key={tc.id} className={`test-case-row ${tc.passed ? "passed" : "failed"}`}>
          <div className="test-case-status">
            {tc.passed ? <CheckCircle2 size={16} /> : <XCircle size={16} />}
            <span>Test Case {tc.id}{tc.isSample ? " (Sample)" : ""}</span>
          </div>
          <div className="test-case-detail">
            <div><strong>Input:</strong> {tc.input}</div>
            <div><strong>Expected:</strong> {tc.expectedOutput}</div>
            <div><strong>Got:</strong> {tc.actualOutput}</div>
          </div>
        </div>
      ))}
    </div>
  );
}

function Coding() {
  const navigate = useNavigate();
  const { theme } = useTheme();
  const editorTheme = theme === "dark" ? "vs-dark" : "vs";
  const { can, loading: planLoading, pro, owner, limits } = usePlanAccess();
  const isProUser = !!(pro || owner);
  const maxQuestions = isProUser
    ? 10
    : limits?.codingMaxQuestions || FREE_CODING_MAX_QUESTIONS;
  const reportRef = useRef(null);
  const [company, setCompany] = useState(savedCodingSession?.company ?? "TCS");
  const [customCompany, setCustomCompany] = useState(savedCodingSession?.customCompany ?? "");
  const [topic, setTopic] = useState(savedCodingSession?.topic ?? "");
  const [difficulty, setDifficulty] = useState(savedCodingSession?.difficulty ?? "Medium");
  const [questionCount, setQuestionCount] = useState(savedCodingSession?.questionCount ?? "");
  const [language, setLanguage] = useState(savedCodingSession?.language ?? "javascript");
  const [questions, setQuestions] = useState(savedCodingSession?.questions ?? []);
  const [currentQuestion, setCurrentQuestion] = useState(savedCodingSession?.currentQuestion ?? 0);
  const [code, setCode] = useState(
    savedCodingSession?.code ??
      CODE_TEMPLATES[savedCodingSession?.language ?? "javascript"]
  );
  const [codes, setCodes] = useState(savedCodingSession?.codes ?? []);
  const [testResults, setTestResults] = useState(savedCodingSession?.testResults ?? []);
  const [allTestResults, setAllTestResults] = useState(savedCodingSession?.allTestResults ?? []);
  const [loading, setLoading] = useState(false);
  const [runningTests, setRunningTests] = useState(false);
  const [evaluating, setEvaluating] = useState(savedCodingSession?.evaluating ?? false);
  const [submitted, setSubmitted] = useState(savedCodingSession?.submitted ?? false);
  const [report, setReport] = useState(savedCodingSession?.report ?? "");
  const [error, setError] = useState("");

  const interviewActive = questions.length > 0 && !submitted;

  useEffect(() => {
    const handleBeforeUnload = (e) => {
      if (interviewActive) {
        e.preventDefault();
        e.returnValue = "";
      }
    };
    window.addEventListener("beforeunload", handleBeforeUnload);
    return () => window.removeEventListener("beforeunload", handleBeforeUnload);
  }, [interviewActive]);

  useEffect(() => {
    if (!questions.length) {
      if (!submitted) clearSessionStorage(CODING_SESSION_KEY, CODING_SESSION_FLAG);
      return;
    }

    writeSession(CODING_SESSION_KEY, {
      company,
      customCompany,
      topic,
      difficulty,
      questionCount,
      language,
      questions,
      currentQuestion,
      code,
      codes,
      testResults,
      allTestResults,
      submitted,
      evaluating,
      report,
    });

    if (!submitted) {
      sessionStorage.setItem(CODING_SESSION_FLAG, "true");
    } else {
      sessionStorage.removeItem(CODING_SESSION_FLAG);
    }
  }, [
    company,
    customCompany,
    topic,
    difficulty,
    questionCount,
    language,
    questions,
    currentQuestion,
    code,
    codes,
    testResults,
    allTestResults,
    submitted,
    evaluating,
    report,
  ]);

  const saveCurrentCode = () => {
    const updated = [...codes];
    updated[currentQuestion] = code;
    setCodes(updated);
    return updated;
  };

  const resolveCompany = () => {
    if (company === "Other") return customCompany.trim();
    return company.trim();
  };

  const startSession = async () => {
    setError("");
    setReport("");
    const selectedCompany = resolveCompany();
    if (!selectedCompany) {
      setError("Please choose a company.");
      return;
    }
    if (!isProUser && isTopTierCompany(selectedCompany)) {
      setError(
        "Top-tier companies (Google, Amazon, Meta, etc.) need Career Pro. Pick a service company on Free, or upgrade."
      );
      return;
    }
    if (!topic.trim()) {
      setError("Please enter a topic for the coding questions.");
      return;
    }
    if (!isLabelText(topic)) {
      setError(labelTextError("Topic"));
      return;
    }
    if (!isLabelText(selectedCompany)) {
      setError(labelTextError("Company name"));
      return;
    }
    if (!questionCount || Number(questionCount) < 1) {
      setError("Please enter the number of questions (at least 1).");
      return;
    }
    if (!isProUser && Number(questionCount) > maxQuestions) {
      setError(`Free plan allows up to ${maxQuestions} coding questions. Upgrade to Pro for more.`);
      return;
    }

    setLoading(true);
    try {
      const res = await authFetch("/api/coding/generate", {
        method: "POST",
        body: JSON.stringify({
          company: selectedCompany,
          topic,
          difficulty,
          questionCount: Number(questionCount)
        })
      });
      const raw = await res.text();
      if (!res.ok) {
        let msg = raw;
        try {
          const j = JSON.parse(raw);
          msg = j.message || j.error || raw;
        } catch { /* plain text */ }
        setError(msg || "Failed to generate coding questions.");
        setLoading(false);
        return;
      }
      const parsed = JSON.parse(raw);
      const list = Array.isArray(parsed) ? parsed : [parsed];
      setQuestions(list);
      setCodes(new Array(list.length).fill(""));
      setAllTestResults(new Array(list.length).fill(null));
      setTestResults([]);
      setCurrentQuestion(0);
      setCode(CODE_TEMPLATES[language]);
      setSubmitted(false);
      sessionStorage.setItem(CODING_SESSION_FLAG, "true");
    } catch {
      setError("Failed to generate coding questions. Please try again.");
    }
    setLoading(false);
  };

  const runTests = async () => {
    const q = questions[currentQuestion];
    if (!q || !code.trim()) return;

    setRunningTests(true);
    setTestResults([]);
    try {
      const res = await authFetch("/api/coding/run-tests", {
        method: "POST",
        body: JSON.stringify({
          problem: JSON.stringify(q),
          code,
          language,
          testCases: q.testCases || []
        })
      });
      const raw = await res.text();
      const results = JSON.parse(raw);
      setTestResults(results);

      const updatedAll = [...allTestResults];
      updatedAll[currentQuestion] = results;
      setAllTestResults(updatedAll);
    } catch {
      setError("Failed to run test cases.");
    }
    setRunningTests(false);
  };

  const goToQuestion = (index) => {
    saveCurrentCode();
    setCurrentQuestion(index);
    setCode(codes[index] || CODE_TEMPLATES[language]);
    setTestResults(allTestResults[index] || []);
  };

  const nextQuestion = () => {
    saveCurrentCode();
    if (currentQuestion < questions.length - 1) {
      const next = currentQuestion + 1;
      setCurrentQuestion(next);
      setCode(codes[next] || CODE_TEMPLATES[language]);
      setTestResults(allTestResults[next] || []);
    }
  };

  const skipQuestion = () => nextQuestion();

  const previousQuestion = () => {
    if (currentQuestion > 0) {
      goToQuestion(currentQuestion - 1);
    }
  };

  const submitSession = async () => {
    const finalCodes = saveCurrentCode();
    const finalTestResults = [...allTestResults];
    if (testResults.length > 0) {
      finalTestResults[currentQuestion] = testResults;
    }
    setSubmitted(true);
    setEvaluating(true);
    setReport("");
    sessionStorage.removeItem(CODING_SESSION_FLAG);

    setTimeout(() => {
      reportRef.current?.scrollIntoView({ behavior: "smooth" });
    }, 100);

    try {
      const res = await authFetch("/api/coding/evaluate-session", {
        method: "POST",
        body: JSON.stringify({
          email: localStorage.getItem("email"),
          company,
          topic,
          difficulty,
          questions,
          codes: finalCodes,
          allTestResults: finalTestResults,
        }),
      });
      setReport(await res.text());
    } catch {
      setError("Failed to generate session report.");
    }
    setEvaluating(false);
  };

  const clearSession = () => {
    clearSessionStorage(CODING_SESSION_KEY, CODING_SESSION_FLAG);
    setQuestions([]);
    setCodes([]);
    setAllTestResults([]);
    setTestResults([]);
    setCurrentQuestion(0);
    setCode(CODE_TEMPLATES[language]);
    setReport("");
    setSubmitted(false);
    setEvaluating(false);
    setCompany("");
    setTopic("");
    setQuestionCount("");
    setError("");
  };

  const handleLanguageChange = (lang) => {
    setLanguage(lang);
    setCode(CODE_TEMPLATES[lang] || "");
  };

  const monacoLang = LANGUAGES.find((l) => l.id === language)?.monaco || "javascript";
  const progress = questions.length > 0 ? ((currentQuestion + 1) / questions.length) * 100 : 0;
  const currentProblem = questions[currentQuestion];

  return (
    <AppLayout wide>
      <FeaturePageGate allowed={can("coding")} featureKey="coding" loading={planLoading}>
      <div className="page-header">
        <span className="page-badge"><Code2 size={12} /> Coding Round</span>
        <h1>Coding Interview</h1>
        <p>Company-style coding round with multi-language editor, test cases, and session report.</p>
      </div>

      {interviewActive && (
        <div className="alert alert-warning">
          <AlertTriangle size={18} />
          Coding session in progress — your work is saved if you leave and come back.
        </div>
      )}

      {error && (
        <div className="alert alert-error" style={{ marginBottom: "1rem" }}>
          <AlertTriangle size={18} /> {error}
        </div>
      )}

      {!interviewActive && !report && (
        <div className="setup-card">
          {!isProUser && (
            <p className="form-hint" style={{ marginBottom: "0.85rem" }}>
              Free plan: up to <strong>{maxQuestions} questions</strong> · service companies only.
              Top-tier companies need{" "}
              <button type="button" className="link-btn" onClick={() => navigate("/pricing")}>
                Career Pro
              </button>
              .
            </p>
          )}
          <div className="form-row">
            <div className="form-group">
              <label className="form-label">Company</label>
              <select value={company} onChange={(e) => setCompany(e.target.value)}>
                {COMPANIES.map((c) => (
                  <option key={c.name} value={c.name} disabled={!isProUser && c.topTier}>
                    {c.name}{!isProUser && c.topTier ? " (Pro)" : ""}
                  </option>
                ))}
              </select>
            </div>
            {company === "Other" && (
              <div className="form-group">
                <label className="form-label">Company name</label>
                <input
                  type="text"
                  placeholder="Enter company name"
                  value={customCompany}
                  onChange={(e) => setCustomCompany(sanitizeLabelInput(e.target.value))}
                />
              </div>
            )}
            <div className="form-group">
              <label className="form-label">Topic</label>
              <input
                type="text"
                placeholder="e.g. Arrays, Dynamic Programming, Trees"
                value={topic}
                onChange={(e) => setTopic(sanitizeLabelInput(e.target.value))}
              />
            </div>
            <div className="form-group">
              <label className="form-label">Difficulty</label>
              <select value={difficulty} onChange={(e) => setDifficulty(e.target.value)}>
                <option>Easy</option>
                <option>Medium</option>
                <option>Hard</option>
              </select>
            </div>
            <div className="form-group">
              <label className="form-label">Number of Questions</label>
              <input
                type="number"
                min="1"
                max={maxQuestions}
                placeholder={`1–${maxQuestions}`}
                value={questionCount}
                onChange={(e) => setQuestionCount(e.target.value)}
              />
              {!isProUser && <p className="form-hint">Free max: {maxQuestions}</p>}
            </div>
          </div>
          <button onClick={startSession} disabled={loading}>
            <Sparkles size={18} />
            {loading ? "Generating..." : "Start Coding Round"}
          </button>
        </div>
      )}

      {interviewActive && currentProblem && (
        <>
          <div className="progress-bar">
            <div className="progress-fill" style={{ width: `${progress}%` }} />
          </div>

          <div className="coding-workspace">
            <div className="coding-problem-panel">
              <div className="coding-panel-header">
                <h2>Question {currentQuestion + 1} of {questions.length}</h2>
                <span className="difficulty-badge">{difficulty}</span>
              </div>
              <div className="coding-problem-content">
                <ProblemView problem={currentProblem} />
              </div>
            </div>

            <div className="coding-editor-panel">
              <div className="coding-panel-header">
                <div className="coding-editor-toolbar">
                  <select
                    className="lang-select"
                    value={language}
                    onChange={(e) => handleLanguageChange(e.target.value)}
                  >
                    {LANGUAGES.map((lang) => (
                      <option key={lang.id} value={lang.id}>{lang.label}</option>
                    ))}
                  </select>
                  <button type="button" className="btn-secondary btn-sm" onClick={runTests}
                    disabled={runningTests || !code.trim()}>
                    <Play size={14} />
                    Run Tests
                  </button>
                </div>
              </div>

              <div className="monaco-wrapper">
                <Editor
                  height="360px"
                  language={monacoLang}
                  theme={editorTheme}
                  value={code}
                  onChange={(val) => setCode(val || "")}
                  options={{
                    fontSize: 14,
                    minimap: { enabled: false },
                    scrollBeyondLastLine: false,
                    padding: { top: 16 },
                    wordWrap: "on",
                    automaticLayout: true
                  }}
                />
              </div>

              <TestResults results={testResults} running={runningTests} />

              <div className="question-buttons" style={{ padding: "1rem 1.25rem" }}>
                <button type="button" className="btn-secondary" onClick={previousQuestion}
                  disabled={currentQuestion === 0}>
                  <ChevronLeft size={18} /> Previous
                </button>

                {currentQuestion < questions.length - 1 ? (
                  <>
                    <button type="button" className="btn-ghost" onClick={skipQuestion}>
                      <SkipForward size={18} /> Skip
                    </button>
                    <button type="button" onClick={nextQuestion}>
                      Next <ChevronRight size={18} />
                    </button>
                  </>
                ) : (
                  <button type="button" className="btn-danger" onClick={submitSession}>
                    <Send size={18} /> Submit Session
                  </button>
                )}
              </div>
            </div>
          </div>

          <div className="button-group" style={{ marginTop: "1rem" }}>
            <button type="button" className="btn-ghost" onClick={clearSession}>
              <RotateCcw size={16} /> End &amp; Clear Session
            </button>
          </div>
        </>
      )}

      <div ref={reportRef}>
        {evaluating && (
          <div className="question-card evaluating-card" style={{ marginTop: "1.5rem" }}>
            <h2>Generating your coding session report...</h2>
            <p>Analyzing all questions, test results, and code quality.</p>
            <div className="loader" />
          </div>
        )}

        {report && (
          <div style={{ marginTop: "1.5rem" }}>
            <AIReport content={report} type="coding" />
            <div className="button-group" style={{ marginTop: "1.25rem" }}>
              <button type="button" onClick={clearSession}>Start New Session</button>
            </div>
          </div>
        )}
      </div>
      </FeaturePageGate>
    </AppLayout>
  );
}

export default Coding;
