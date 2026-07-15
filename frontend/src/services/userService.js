import api, { API_BASE } from "./api";

export function saveUserProfile(user) {
  if (!user) return;
  localStorage.setItem("user", JSON.stringify(user));
  localStorage.setItem("email", user.email);
  window.dispatchEvent(new CustomEvent("profile-updated", { detail: user }));
}

export function getStoredUser() {
  try {
    const raw = localStorage.getItem("user");
    return raw ? JSON.parse(raw) : null;
  } catch {
    return null;
  }
}

export function getPhotoUrl(profilePhotoUrl) {
  if (!profilePhotoUrl) return null;
  if (profilePhotoUrl.startsWith("http")) return profilePhotoUrl;
  return `${API_BASE}${profilePhotoUrl}`;
}

export function getDisplayName(user) {
  if (!user) return "there";
  if (user.name?.trim()) return user.name.trim();
  if (user.email) return user.email.split("@")[0];
  return "there";
}

export async function fetchProfile() {
  const res = await api.get("/api/profile/me");
  saveUserProfile(res.data);
  return res.data;
}

export async function updateProfile(data) {
  const res = await api.put("/api/profile", data);
  saveUserProfile(res.data);
  return res.data;
}

export async function uploadProfilePhoto(file) {
  const formData = new FormData();
  formData.append("file", file);
  const res = await api.post("/api/profile/photo", formData, {
    headers: { "Content-Type": "multipart/form-data" },
  });
  saveUserProfile(res.data);
  return res.data;
}

export async function removeProfilePhoto() {
  const res = await api.delete("/api/profile/photo");
  saveUserProfile(res.data);
  return res.data;
}

export async function changePassword(currentPassword, newPassword) {
  const res = await api.put("/api/profile/password", {
    currentPassword,
    newPassword,
  });
  return res.data;
}

export async function deleteAccount(password) {
  const res = await api.delete("/api/profile", {
    data: { password: password || "" },
  });
  return res.data;
}
