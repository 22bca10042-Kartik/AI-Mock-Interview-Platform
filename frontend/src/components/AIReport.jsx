import ReactMarkdown from "react-markdown";
import {
  Trophy,
  TrendingUp,
  AlertCircle,
  Lightbulb,
  CheckCircle2,
  Target,
  MessageSquare,
  FileSearch
} from "lucide-react";

function extractScore(text) {
  const patterns = [
    /(?:overall\s+)?score[:\s]*(\d+(?:\.\d+)?)\s*\/\s*10/i,
    /resume\s+score[:\s]*(\d+(?:\.\d+)?)\s*\/\s*10/i,
    /code\s+score[:\s]*(\d+(?:\.\d+)?)\s*\/\s*10/i,
    /(\d+(?:\.\d+)?)\s*\/\s*10/
  ];
  for (const pattern of patterns) {
    const match = text.match(pattern);
    if (match) return Math.min(10, Math.max(0, parseFloat(match[1])));
  }
  return null;
}

function getScoreColor(score) {
  const dark =
    typeof document !== "undefined" &&
    document.documentElement.getAttribute("data-theme") === "dark";
  if (score >= 8) {
    return {
      ring: "#22c55e",
      bg: dark ? "#052e16" : "#f0fdf4",
      label: "Excellent",
    };
  }
  if (score >= 6) {
    return {
      ring: "#818cf8",
      bg: dark ? "#312e81" : "#eef2ff",
      label: "Good",
    };
  }
  if (score >= 4) {
    return {
      ring: "#f59e0b",
      bg: dark ? "#451a03" : "#fffbeb",
      label: "Fair",
    };
  }
  return {
    ring: "#ef4444",
    bg: dark ? "#450a0a" : "#fef2f2",
    label: "Needs Work",
  };
}

function getSectionIcon(title) {
  const t = title.toLowerCase();
  if (t.includes("strength") || t.includes("executive")) return CheckCircle2;
  if (t.includes("improve") || t.includes("weak") || t.includes("gap")) return AlertCircle;
  if (t.includes("recommend") || t.includes("action") || t.includes("tip")) return Lightbulb;
  if (t.includes("question") || t.includes("review") || t.includes("behavioral") || t.includes("technical") || t.includes("project")) return MessageSquare;
  if (t.includes("verdict") || t.includes("target")) return Target;
  if (t.includes("ats") || t.includes("section")) return FileSearch;
  return TrendingUp;
}

function parseSections(markdown) {
  const lines = markdown.split("\n");
  const sections = [];
  let current = null;

  for (const line of lines) {
    const h2Match = line.match(/^##\s+(.+)/);
    if (h2Match) {
      if (current) sections.push(current);
      current = { title: h2Match[1].replace(/\*+/g, "").trim(), content: [] };
      continue;
    }
    if (current) {
      current.content.push(line);
    }
  }
  if (current) sections.push(current);

  return sections.map((s) => ({
    ...s,
    body: s.content.join("\n").trim()
  })).filter((s) => s.body.length > 0);
}

function ScoreRing({ score }) {
  const colors = getScoreColor(score);
  const circumference = 2 * Math.PI * 54;
  const offset = circumference - (score / 10) * circumference;

  return (
    <div className="score-ring-container">
      <svg className="score-ring" viewBox="0 0 120 120">
        <circle cx="60" cy="60" r="54" className="score-ring-track" fill="none" stroke="currentColor" strokeWidth="8" />
        <circle
          cx="60"
          cy="60"
          r="54"
          fill="none"
          stroke={colors.ring}
          strokeWidth="8"
          strokeLinecap="round"
          strokeDasharray={circumference}
          strokeDashoffset={offset}
          transform="rotate(-90 60 60)"
          style={{ transition: "stroke-dashoffset 1s ease" }}
        />
      </svg>
      <div className="score-ring-label">
        <span className="score-value">{score}</span>
        <span className="score-max">/10</span>
        <span className="score-tier" style={{ color: colors.ring }}>{colors.label}</span>
      </div>
    </div>
  );
}

const REPORT_META = {
  interview: {
    title: "Interview Evaluation Report",
    subtitle: "Detailed AI analysis of your mock interview performance",
    icon: Trophy
  },
  resume: {
    title: "Resume Analysis Report",
    subtitle: "AI-powered insights to strengthen your resume",
    icon: FileSearch
  },
  questions: {
    title: "Personalized Interview Questions",
    subtitle: "Questions tailored to your resume and experience",
    icon: MessageSquare
  },
  coding: {
    title: "Code Evaluation Report",
    subtitle: "AI analysis of your solution's correctness and quality",
    icon: Trophy
  }
};

function AIReport({ content, type = "interview" }) {
  if (!content || content.trim().length === 0) return null;

  const isPlainMessage =
    !content.includes("##") &&
    !content.includes("**") &&
    content.length < 200;

  if (isPlainMessage) {
    return (
      <div className="alert alert-warning">
        <AlertCircle size={18} />
        {content}
      </div>
    );
  }

  const score = extractScore(content);
  const sections = parseSections(content);
  const meta = REPORT_META[type] || REPORT_META.interview;
  const HeaderIcon = meta.icon;

  const scoreSection = sections.find((s) =>
    /score/i.test(s.title)
  );
  const contentSections = sections.filter((s) => !/score/i.test(s.title));

  return (
    <div className="ai-report">
      <div className="ai-report-header">
        <div className="ai-report-header-text">
          <div className="report-icon">
            <HeaderIcon size={22} />
          </div>
          <div>
            <h2>{meta.title}</h2>
            <p>{meta.subtitle}</p>
          </div>
        </div>
        {score !== null && <ScoreRing score={score} />}
      </div>

      {scoreSection && (
        <div className="ai-report-score-banner">
          <Trophy size={18} />
          <span>{scoreSection.title.replace(/\*+/g, "")}</span>
        </div>
      )}

      <div className="ai-report-sections">
        {contentSections.map((section, idx) => {
          const Icon = getSectionIcon(section.title);
          const isQuestionSection =
            /question|review|behavioral|technical|project|gap/i.test(section.title);

          return (
            <div
              key={idx}
              className={`ai-report-section${isQuestionSection ? " ai-report-section-questions" : ""}`}
            >
              <div className="ai-report-section-header">
                <div className="ai-report-section-icon">
                  <Icon size={16} />
                </div>
                <h3>{section.title.replace(/\*+/g, "")}</h3>
              </div>
              <div className="ai-report-markdown">
                <ReactMarkdown>{section.body}</ReactMarkdown>
              </div>
            </div>
          );
        })}
      </div>

      {sections.length === 0 && (
        <div className="ai-report-markdown ai-report-fallback">
          <ReactMarkdown>{content}</ReactMarkdown>
        </div>
      )}
    </div>
  );
}

export default AIReport;
