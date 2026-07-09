import api from "./api";

export async function getMyInterviews() {
  const { data } = await api.get("/api/interviews");
  return data;
}

export async function getInterviewDetail(id) {
  const { data } = await api.get(`/api/interviews/${id}`);
  return data;
}

export const INTERVIEW_TYPE_LABELS = {
  LIVE_VIDEO: "Pro Video Interview",
  TEXT_PRACTICE: "Text Practice",
  CODING: "Coding Round",
  VIDEO: "Video Interview",
};

export function interviewTypeLabel(type) {
  return INTERVIEW_TYPE_LABELS[type] || "Interview";
}
