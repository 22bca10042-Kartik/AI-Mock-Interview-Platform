import { useEffect, useState } from "react";
import { useNavigate } from "react-router-dom";
import {
  Video,
  Mic,
  FileText,
  Code,
  History,
  ArrowRight,
  Trophy,
  TrendingUp,
  Lightbulb,
  PlayCircle,
  Zap,
  Target,
  Flame,
  Star,
  ChevronRight,
  Code2,
  MessageSquare,
  Calendar,
  Briefcase,
  MapPin,
  Crown,
} from "lucide-react";
import { BRAND_TAGLINE } from "../config/brand";
import AppLayout from "../components/AppLayout";
import ReferralShareCard from "../components/ReferralShareCard";
import { useProfile } from "../hooks/useProfile";
import { usePlanAccess } from "../hooks/usePlanAccess";
import { getDisplayName, getPhotoUrl } from "../services/userService";
import { getMyInterviews, interviewTypeLabel } from "../services/historyService";

const QUICK_START = [
  { id: "text", label: "Text Practice", hint: "Chat-style mock interview", icon: Mic, path: "/home", feature: "textInterview", proOnly: false },
  { id: "coding", label: "Coding Round", hint: "Timed coding problems", icon: Code, path: "/coding", feature: "coding", proOnly: false },
  { id: "resume", label: "Resume Scan", hint: "AI resume feedback", icon: FileText, path: "/resume", feature: "resume", proOnly: false },
  { id: "video", label: "Video Interview", hint: "Live proctor-style session", icon: Video, path: "/interview", feature: "videoInterview", proOnly: true },
];

const TIPS = [
  "Practice answering out loud — video interviews reward clear spoken communication.",
  "Review your interview history to spot weak topics before your next session.",
  "Keep your resume updated so AI-generated questions stay relevant to your experience.",
  "Alternate coding rounds with behavioral practice to cover both technical and soft skills.",
];

const WEEKLY_GOAL = 3;

function getActiveSession() {
  if (sessionStorage.getItem("interviewRunning") === "true") {
    return { label: "Video interview in progress", path: "/interview" };
  }
  if (sessionStorage.getItem("textInterviewRunning") === "true") {
    return { label: "Text practice in progress", path: "/home" };
  }
  if (sessionStorage.getItem("codingRunning") === "true") {
    return { label: "Coding round in progress", path: "/coding" };
  }
  return null;
}

function dayKey(date) {
  const d = new Date(date);
  return `${d.getFullYear()}-${d.getMonth()}-${d.getDate()}`;
}

function computeStreak(interviews) {
  const days = new Set(
    interviews.filter((i) => i.interviewDate).map((i) => dayKey(i.interviewDate))
  );
  if (days.size === 0) return 0;

  let cursor = new Date();
  cursor.setHours(0, 0, 0, 0);
  if (!days.has(dayKey(cursor))) {
    cursor.setDate(cursor.getDate() - 1);
  }
  if (!days.has(dayKey(cursor))) return 0;

  let streak = 0;
  while (days.has(dayKey(cursor))) {
    streak += 1;
    cursor.setDate(cursor.getDate() - 1);
  }
  return streak;
}

function getWeekStartMonday(date = new Date()) {
  const start = new Date(date);
  start.setHours(0, 0, 0, 0);
  const day = start.getDay();
  const daysSinceMonday = day === 0 ? 6 : day - 1;
  start.setDate(start.getDate() - daysSinceMonday);
  return start;
}

function countThisWeek(interviews) {
  const weekStart = getWeekStartMonday();
  return interviews.filter(
    (i) => i.interviewDate && new Date(i.interviewDate).getTime() >= weekStart.getTime()
  ).length;
}

function computeStats(interviews) {
  const scored = interviews.filter((i) => i.score != null);
  const avgScore =
    scored.length > 0
      ? scored.reduce((sum, i) => sum + i.score, 0) / scored.length
      : null;
  const bestScore =
    scored.length > 0 ? Math.max(...scored.map((i) => i.score)) : null;

  const byType = { LIVE_VIDEO: 0, TEXT_PRACTICE: 0, CODING: 0 };
  for (const item of interviews) {
    const type = item.interviewType === "VIDEO" ? "LIVE_VIDEO" : item.interviewType;
    if (byType[type] != null) byType[type] += 1;
  }

  return {
    total: interviews.length,
    avgScore: avgScore != null ? avgScore.toFixed(1) : "—",
    bestScore: bestScore != null ? bestScore.toFixed(1) : "—",
    streak: computeStreak(interviews),
    weekCount: countThisWeek(interviews),
    byType,
  };
}

function getRecommendation({ interviews, completion, targetRole }) {
  if (completion < 70) {
    return {
      title: "Complete your profile",
      body: "A fuller profile helps AI tailor interview questions to your background and goals.",
      cta: "Go to profile",
      path: "/profile",
      icon: Target,
    };
  }
  if (interviews.length === 0) {
    return {
      title: "Start your first mock interview",
      body: "Try a proctored video interview — the closest experience to a real hiring loop.",
      cta: "Start video interview",
      path: "/interview",
      icon: Video,
    };
  }
  const videoCount = interviews.filter(
    (i) => i.interviewType === "LIVE_VIDEO" || i.interviewType === "VIDEO"
  ).length;
  if (videoCount === 0) {
    return {
      title: "Try a live video round",
      body: "You've practiced other formats — video interviews add proctoring, voice, and realism.",
      cta: "Start video interview",
      path: "/interview",
      icon: Video,
    };
  }
  const scored = interviews.filter((i) => i.score != null);
  const avg =
    scored.length > 0
      ? scored.reduce((s, i) => s + i.score, 0) / scored.length
      : 10;
  if (avg < 6) {
    return {
      title: "Sharpen with text practice",
      body: "Your recent scores suggest more reps on fundamentals. Text practice is fast and focused.",
      cta: "Text practice",
      path: "/home",
      icon: Mic,
    };
  }
  const role = targetRole || "your target role";
  return {
    title: "Analyze your resume",
    body: `You're on track — upload your resume for ${role}-specific questions and ATS feedback.`,
    cta: "Resume analyzer",
    path: "/resume",
    icon: FileText,
  };
}

function typeIcon(type) {
  if (type === "LIVE_VIDEO" || type === "VIDEO") return Video;
  if (type === "CODING") return Code2;
  return MessageSquare;
}

function formatRelativeDate(value) {
  if (!value) return "Recently";
  const date = new Date(value);
  const diffMs = Date.now() - date.getTime();
  const diffDays = Math.floor(diffMs / (24 * 60 * 60 * 1000));
  if (diffDays === 0) return "Today";
  if (diffDays === 1) return "Yesterday";
  if (diffDays < 7) return `${diffDays} days ago`;
  return date.toLocaleDateString(undefined, { month: "short", day: "numeric" });
}

function scoreBadgeClass(score) {
  if (score == null) return "muted";
  if (score >= 8) return "high";
  if (score >= 6) return "mid";
  return "low";
}

function Dashboard() {
  const navigate = useNavigate();
  const { user } = useProfile();
  const { can, owner, pro, remaining, limits, status, loading: planLoading } = usePlanAccess();
  const displayName = getDisplayName(user);
  const photoUrl = getPhotoUrl(user?.profilePhotoUrl);
  const completion = user?.profileCompletion ?? 0;
  const [interviews, setInterviews] = useState([]);
  const [stats, setStats] = useState({
    total: 0,
    avgScore: "—",
    bestScore: "—",
    streak: 0,
    weekCount: 0,
    byType: { LIVE_VIDEO: 0, TEXT_PRACTICE: 0, CODING: 0 },
  });
  const [activeSession, setActiveSession] = useState(getActiveSession);
  const tipIndex = new Date().getDate() % TIPS.length;

  const recent = interviews.slice(0, 4);
  const recommendation = getRecommendation({
    interviews,
    completion,
    targetRole: user?.jobTitle,
  });
  const RecIcon = recommendation.icon;
  const weekProgress = Math.min(100, (stats.weekCount / WEEKLY_GOAL) * 100);
  const skills = (user?.skills || []).slice(0, 6);
  const typeBreakdown = [
    { key: "LIVE_VIDEO", label: "Video", count: stats.byType.LIVE_VIDEO, color: "#6366f1" },
    { key: "TEXT_PRACTICE", label: "Text", count: stats.byType.TEXT_PRACTICE, color: "#22c55e" },
    { key: "CODING", label: "Coding", count: stats.byType.CODING, color: "#f59e0b" },
  ];
  const typeTotal = typeBreakdown.reduce((s, t) => s + t.count, 0) || 1;

  useEffect(() => {
    getMyInterviews()
      .then((data) => {
        setInterviews(data);
        setStats(computeStats(data));
      })
      .catch(() => {});
  }, []);

  useEffect(() => {
    const interval = setInterval(() => setActiveSession(getActiveSession()), 500);
    return () => clearInterval(interval);
  }, []);

  return (
    <AppLayout wide>
      <div className="dashboard-hero">
        <div className="dashboard-hero-user">
          {photoUrl ? (
            <img src={photoUrl} alt="" className="dashboard-avatar" />
          ) : (
            <div className="dashboard-avatar dashboard-avatar-placeholder">
              {(displayName[0] || "U").toUpperCase()}
            </div>
          )}
          <div className="dashboard-hero-copy">
            <h1>Welcome back, {displayName}</h1>
            <p>{BRAND_TAGLINE} — your interview command center.</p>
            {user?.jobTitle && (
              <p className="dashboard-hero-role">
                <Briefcase size={14} />
                {user.jobTitle}
                {user.location ? (
                  <>
                    <span className="dashboard-hero-dot">·</span>
                    <MapPin size={14} />
                    {user.location}
                  </>
                ) : null}
              </p>
            )}
          </div>
        </div>

        <div className="dashboard-hero-aside">
          {(owner || pro) && (
            <div className="plan-status-card">
              <Crown size={18} />
              <div>
                <strong>{owner ? "Owner access" : "Career Pro"}</strong>
                <span>{owner ? "Free forever · all features unlocked" : "Unlimited practice active"}</span>
              </div>
            </div>
          )}
          {!owner && !pro && remaining && (
            <div className="usage-meter-card">
              <div className="usage-meter-head">
                <span className="usage-meter-plan">Free Starter</span>
                <button type="button" className="usage-meter-upgrade" onClick={() => navigate("/pricing")}>
                  Upgrade
                </button>
              </div>
              <div className="usage-meter-grid usage-meter-grid-row">
                {[
                  {
                    key: "text",
                    label: "Text",
                    left: remaining.textInterviews ?? 0,
                    max: limits?.textInterviews ?? 2,
                  },
                  {
                    key: "coding",
                    label: "Coding",
                    left: remaining.codingSessions ?? 0,
                    max: limits?.codingSessions ?? 1,
                  },
                  {
                    key: "resume",
                    label: "Resume",
                    left: remaining.resumeScans ?? 0,
                    max: limits?.resumeScans ?? 1,
                  },
                ].map((row) => {
                  const used = Math.max(0, row.max - row.left);
                  const pct = row.max > 0 ? Math.min(100, (used / row.max) * 100) : 100;
                  return (
                    <div key={row.key} className="usage-meter-row">
                      <div className="usage-meter-row-top">
                        <span>{row.label}</span>
                        <strong>
                          {row.left}/{row.max} left
                        </strong>
                      </div>
                      <div className="usage-meter-track">
                        <div
                          className={`usage-meter-fill${row.left === 0 ? " empty" : ""}`}
                          style={{ width: `${pct}%` }}
                        />
                      </div>
                    </div>
                  );
                })}
              </div>
            </div>
          )}
        </div>
      </div>

      <div className="dashboard-stats dashboard-stats-4">
        <div className="dashboard-stat-card">
          <div className="dashboard-stat-icon">
            <History size={20} />
          </div>
          <div>
            <span className="dashboard-stat-value">{stats.total}</span>
            <span className="dashboard-stat-label">Total sessions</span>
          </div>
        </div>
        <div className="dashboard-stat-card">
          <div className="dashboard-stat-icon accent">
            <Trophy size={20} />
          </div>
          <div>
            <span className="dashboard-stat-value">{stats.avgScore}</span>
            <span className="dashboard-stat-label">Average score</span>
          </div>
        </div>
        <div className="dashboard-stat-card">
          <div className="dashboard-stat-icon warm">
            <Star size={20} />
          </div>
          <div>
            <span className="dashboard-stat-value">{stats.bestScore}</span>
            <span className="dashboard-stat-label">Best score</span>
          </div>
        </div>
        <div className="dashboard-stat-card">
          <div className="dashboard-stat-icon streak">
            <Flame size={20} />
          </div>
          <div>
            <span className="dashboard-stat-value">{stats.streak}</span>
            <span className="dashboard-stat-label">Day streak</span>
          </div>
        </div>
      </div>

      {activeSession && (
        <button
          type="button"
          className="dashboard-continue-banner"
          onClick={() => navigate(activeSession.path)}
        >
          <PlayCircle size={22} />
          <span>
            <strong>{activeSession.label}</strong>
            <small>Pick up where you left off</small>
          </span>
          <ArrowRight size={18} />
        </button>
      )}

      <div className="dashboard-two-col">
        <div className="dashboard-panel">
          <div className="dashboard-panel-header">
            <Zap size={18} />
            <h3>Quick start</h3>
          </div>
          <div className="qs-list">
            {QUICK_START.map((item) => {
              const Icon = item.icon;
              const allowed = planLoading ? !!(pro || owner) || can(item.feature) : can(item.feature);
              const statusLabel = planLoading
                ? "…"
                : allowed
                  ? "Available"
                  : item.proOnly
                    ? "Pro required"
                    : "Quota used";
              return (
                <button
                  key={item.id}
                  type="button"
                  className={`qs-item${allowed || planLoading ? " is-open" : " is-locked"}`}
                  onClick={() => navigate(allowed ? item.path : "/pricing")}
                >
                  <span className="qs-item-icon">
                    <Icon size={18} />
                  </span>
                  <span className="qs-item-body">
                    <strong>{item.label}</strong>
                    <small>{item.hint}</small>
                  </span>
                  <span className={`qs-item-status${allowed || planLoading ? " open" : item.proOnly ? " pro" : " quota"}`}>
                    {statusLabel}
                  </span>
                  <ChevronRight size={16} className="qs-item-arrow" />
                </button>
              );
            })}
          </div>
          <div className="dashboard-tip-inline">
            <Lightbulb size={16} />
            <span>{TIPS[tipIndex]}</span>
          </div>
        </div>

        <div className="dashboard-panel dashboard-panel-recommend">
          <div className="dashboard-panel-header">
            <Target size={18} />
            <h3>Recommended next step</h3>
          </div>
          <button
            type="button"
            className="dashboard-recommend-card"
            onClick={() => {
              const path = recommendation.path;
              if (path === "/interview" && !can("videoInterview")) {
                navigate("/pricing");
                return;
              }
              if (path === "/coding" && !can("coding")) {
                navigate("/pricing");
                return;
              }
              if (path === "/resume" && !can("resume")) {
                navigate("/pricing");
                return;
              }
              if (path === "/home" && !can("textInterview")) {
                navigate("/pricing");
                return;
              }
              navigate(path);
            }}
          >
            <div className="dashboard-recommend-icon">
              <RecIcon size={22} />
            </div>
            <div className="dashboard-recommend-text">
              <strong>{recommendation.title}</strong>
              <p>{recommendation.body}</p>
              <span className="dashboard-recommend-cta">
                {recommendation.cta} <ArrowRight size={14} />
              </span>
            </div>
          </button>

          <div className="dashboard-weekly-goal">
            <div className="dashboard-weekly-goal-header">
              <Calendar size={16} />
              <span>Weekly goal — {stats.weekCount}/{WEEKLY_GOAL} sessions</span>
            </div>
            <div className="dashboard-progress-track">
              <div
                className="dashboard-progress-fill"
                style={{ width: `${weekProgress}%` }}
              />
            </div>
          </div>

          <div className="dashboard-checklist">
            <div className="dashboard-checklist-head">Prep checklist</div>
            <ul>
              {[
                {
                  id: "profile",
                  label: "Profile at least 70% complete",
                  done: completion >= 70,
                  action: () => navigate("/profile"),
                },
                {
                  id: "text",
                  label: "Complete a text practice",
                  done: (stats.byType.TEXT_PRACTICE || 0) > 0,
                  action: () => navigate(can("textInterview") ? "/home" : "/pricing"),
                },
                {
                  id: "coding",
                  label: "Finish one coding round",
                  done: (stats.byType.CODING || 0) > 0,
                  action: () => navigate(can("coding") ? "/coding" : "/pricing"),
                },
                {
                  id: "resume",
                  label: "Run a resume AI scan",
                  done: (status?.used?.resumeScans ?? 0) > 0,
                  action: () => navigate(can("resume") ? "/resume" : "/pricing"),
                },
                {
                  id: "video",
                  label: "Try a live video interview",
                  done: (stats.byType.LIVE_VIDEO || 0) > 0,
                  action: () => navigate(can("videoInterview") ? "/interview" : "/pricing"),
                },
              ].map((item) => (
                <li key={item.id}>
                  <button
                    type="button"
                    className={`dashboard-check-item${item.done ? " done" : ""}`}
                    onClick={item.action}
                  >
                    <span className="dashboard-check-mark">{item.done ? "✓" : ""}</span>
                    <span>{item.label}</span>
                  </button>
                </li>
              ))}
            </ul>
          </div>
        </div>
      </div>

      <div className="dashboard-two-col">
        <div className="dashboard-panel">
          <div className="dashboard-panel-header">
            <Briefcase size={18} />
            <h3>Career focus</h3>
          </div>
          {user?.jobTitle ? (
            <p className="dashboard-career-title">{user.jobTitle}</p>
          ) : (
            <button
              type="button"
              className="dashboard-career-link"
              onClick={() => navigate("/profile")}
            >
              Add your target role in profile →
            </button>
          )}
          {skills.length > 0 ? (
            <div className="dashboard-skill-tags">
              {skills.map((skill) => (
                <span key={skill} className="dashboard-skill-tag">
                  {skill}
                </span>
              ))}
            </div>
          ) : (
            <p className="dashboard-panel-empty">Add skills in your profile for tailored practice.</p>
          )}
          <div className="dashboard-profile-meter">
            <span>Profile strength</span>
            <div className="dashboard-progress-track">
              <div
                className="dashboard-progress-fill"
                style={{ width: `${completion}%` }}
              />
            </div>
            <span className="dashboard-profile-pct">{completion}%</span>
          </div>
        </div>

        <div className="dashboard-panel">
          <div className="dashboard-panel-header">
            <TrendingUp size={18} />
            <h3>Practice mix</h3>
          </div>
          <div className="dashboard-mix-bars">
            {typeBreakdown.map((item) => (
              <div key={item.key} className="dashboard-mix-row">
                <span className="dashboard-mix-label">{item.label}</span>
                <div className="dashboard-mix-track">
                  <div
                    className="dashboard-mix-fill"
                    style={{
                      width: `${(item.count / typeTotal) * 100}%`,
                      background: item.color,
                    }}
                  />
                </div>
                <span className="dashboard-mix-count">{item.count}</span>
              </div>
            ))}
          </div>
          {stats.total === 0 && (
            <p className="dashboard-panel-empty">No sessions yet — use Quick start above.</p>
          )}
        </div>
      </div>

      <div className="dashboard-panel dashboard-recent-panel">
        <div className="dashboard-panel-header">
          <History size={18} />
          <h3>Recent activity</h3>
          {interviews.length > 0 && (
            <button
              type="button"
              className="dashboard-panel-link"
              onClick={() => navigate("/history")}
            >
              View all <ChevronRight size={16} />
            </button>
          )}
        </div>
        {recent.length === 0 ? (
          <p className="dashboard-panel-empty">Your completed sessions will show up here.</p>
        ) : (
          <ul className="dashboard-recent-list">
            {recent.map((item) => {
              const Icon = typeIcon(item.interviewType);
              return (
                <li key={item.id}>
                  <button
                    type="button"
                    className="dashboard-recent-item"
                    onClick={() => navigate("/history")}
                  >
                    <div className="dashboard-recent-icon">
                      <Icon size={16} />
                    </div>
                    <div className="dashboard-recent-body">
                      <strong>
                        {item.role || interviewTypeLabel(item.interviewType)}
                        {item.company ? ` · ${item.company}` : ""}
                      </strong>
                      <span>{formatRelativeDate(item.interviewDate)}</span>
                    </div>
                    <span className={`dashboard-recent-score ${scoreBadgeClass(item.score)}`}>
                      {item.score != null ? `${item.score}/10` : "—"}
                    </span>
                  </button>
                </li>
              );
            })}
          </ul>
        )}
      </div>

      <ReferralShareCard
        referralCode={status?.referralCode || user?.referralCode || user?.planStatus?.referralCode}
      />
    </AppLayout>
  );
}

export default Dashboard;
