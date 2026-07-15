import { useEffect, useState } from "react";
import { useNavigate } from "react-router-dom";
import {
  History as HistoryIcon,
  Briefcase,
  Calendar,
  ChevronRight,
  Clock,
  Code2,
  Filter,
  MessageSquare,
  Trophy,
  Video,
  X,
} from "lucide-react";
import AppLayout from "../components/AppLayout";
import AIReport from "../components/AIReport";
import {
  getInterviewDetail,
  getMyInterviews,
  interviewTypeLabel,
} from "../services/historyService";

const TYPE_FILTERS = [
  { id: "ALL", label: "All" },
  { id: "LIVE_VIDEO", label: "Video" },
  { id: "TEXT_PRACTICE", label: "Text" },
  { id: "CODING", label: "Coding" },
];

function typeIcon(type) {
  if (type === "LIVE_VIDEO" || type === "VIDEO") return Video;
  if (type === "CODING") return Code2;
  return MessageSquare;
}

function formatDate(value) {
  if (!value) return "Unknown date";
  return new Date(value).toLocaleString(undefined, {
    dateStyle: "medium",
    timeStyle: "short",
  });
}

function scoreClass(score) {
  if (score == null) return "history-score-muted";
  if (score >= 8) return "history-score-high";
  if (score >= 6) return "history-score-mid";
  if (score >= 4) return "history-score-low";
  return "history-score-poor";
}

function History() {
  const navigate = useNavigate();
  const [interviews, setInterviews] = useState([]);
  const [loading, setLoading] = useState(true);
  const [filter, setFilter] = useState("ALL");
  const [selectedId, setSelectedId] = useState(null);
  const [detail, setDetail] = useState(null);
  const [detailLoading, setDetailLoading] = useState(false);
  const [error, setError] = useState("");

  useEffect(() => {
    const token = localStorage.getItem("token");
    if (!token) {
      navigate("/login");
      return;
    }

    getMyInterviews()
      .then(setInterviews)
      .catch(() => setError("Could not load interview history."))
      .finally(() => setLoading(false));
  }, [navigate]);

  const filtered = interviews.filter((item) => {
    if (filter === "ALL") return true;
    if (filter === "LIVE_VIDEO") {
      return item.interviewType === "LIVE_VIDEO" || item.interviewType === "VIDEO";
    }
    return item.interviewType === filter;
  });

  const openDetail = async (id) => {
    setSelectedId(id);
    setDetail(null);
    setDetailLoading(true);
    try {
      const data = await getInterviewDetail(id);
      setDetail(data);
    } catch {
      setError("Could not load interview details.");
      setSelectedId(null);
    }
    setDetailLoading(false);
  };

  const closeDetail = () => {
    setSelectedId(null);
    setDetail(null);
  };

  const reportType =
    detail?.interviewType === "CODING"
      ? "coding"
      : detail?.interviewType === "LIVE_VIDEO"
        ? "interview"
        : "interview";

  return (
    <AppLayout wide>
      <div className="page-header">
        <span className="page-badge">
          <HistoryIcon size={12} />
          History
        </span>
        <h1>Interview History</h1>
        <p>All your practice sessions, coding rounds, and pro video interviews in one place.</p>
      </div>

      {error && <div className="alert alert-error">{error}</div>}

      <div className="history-toolbar">
        <div className="history-filters">
          <Filter size={16} />
          {TYPE_FILTERS.map((item) => (
            <button
              key={item.id}
              type="button"
              className={`history-filter-btn${filter === item.id ? " active" : ""}`}
              onClick={() => setFilter(item.id)}
            >
              {item.label}
            </button>
          ))}
        </div>
        <span className="history-count">{filtered.length} session{filtered.length === 1 ? "" : "s"}</span>
      </div>

      {loading ? (
        <div className="empty-state">
          <div className="loader" />
          <p style={{ marginTop: "1rem", color: "var(--color-text-muted)" }}>
            Loading your interviews...
          </p>
        </div>
      ) : filtered.length === 0 ? (
        <div className="empty-state">
          <div className="empty-state-icon">
            <HistoryIcon size={28} />
          </div>
          <h3>No interviews yet</h3>
          <p>Complete a mock interview to see your history and AI reports here.</p>
        </div>
      ) : (
        <div className="history-list">
          {filtered.map((item) => {
            const Icon = typeIcon(item.interviewType);
            const title = item.company
              ? `${item.company} — ${item.role || "Interview"}`
              : item.role || "Interview session";

            return (
              <button
                key={item.id}
                type="button"
                className="history-session-card"
                onClick={() => openDetail(item.id)}
              >
                <div className="history-session-header">
                  <span
                    className={`history-type-badge history-type-${(item.interviewType || "TEXT").toLowerCase()}`}
                  >
                    <Icon size={14} />
                    {interviewTypeLabel(item.interviewType)}
                  </span>
                  {item.score != null && (
                    <span className={`history-score-pill ${scoreClass(item.score)}`}>
                      <Trophy size={14} />
                      {item.score}/10
                    </span>
                  )}
                </div>

                <h3 className="history-session-title">{title}</h3>

                <div className="history-session-meta">
                  <span className="history-meta-chip">
                    <Calendar size={14} />
                    {formatDate(item.interviewDate)}
                  </span>
                  {item.durationMinutes != null && (
                    <span className="history-meta-chip">
                      <Clock size={14} />
                      {item.durationMinutes} min
                    </span>
                  )}
                  {item.company && item.role && (
                    <span className="history-meta-chip">
                      <Briefcase size={14} />
                      {item.role}
                    </span>
                  )}
                </div>

                <p className="history-session-preview">
                  {item.preview || "Tap to view session details and full AI report."}
                </p>

                <div className="history-session-footer">
                  View report <ChevronRight size={16} />
                </div>
              </button>
            );
          })}
        </div>
      )}

      {selectedId && (
        <div className="history-modal-backdrop" onClick={closeDetail}>
          <div
            className="history-modal"
            onClick={(e) => e.stopPropagation()}
            role="dialog"
            aria-modal="true"
          >
            <div className="history-modal-header">
              <div>
                <span className="history-type-badge">
                  {detail ? interviewTypeLabel(detail.interviewType) : "Loading..."}
                </span>
                <h2>{detail?.role || "Interview session"}</h2>
                {detail?.company && <p className="history-modal-sub">{detail.company}</p>}
              </div>
              <button type="button" className="history-modal-close" onClick={closeDetail}>
                <X size={20} />
              </button>
            </div>

            {detailLoading ? (
              <div className="history-modal-body">
                <div className="loader" />
              </div>
            ) : (
              <div className="history-modal-body">
                {detail?.report ? (
                  <AIReport content={detail.report} type={reportType} />
                ) : (
                  <div className="history-fallback">
                    <h3>Session content</h3>
                    {detail?.questions && (
                      <div className="history-block">
                        <h4>Questions / opening</h4>
                        <pre>{detail.questions}</pre>
                      </div>
                    )}
                    {detail?.answers && (
                      <div className="history-block">
                        <h4>Your answers / transcript</h4>
                        <pre>{detail.answers}</pre>
                      </div>
                    )}
                  </div>
                )}
              </div>
            )}
          </div>
        </div>
      )}
    </AppLayout>
  );
}

export default History;
