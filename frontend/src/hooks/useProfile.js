import { useState, useEffect, useCallback } from "react";
import {
  fetchProfile,
  getStoredUser,
  saveUserProfile,
} from "../services/userService";

export function useProfile({ refreshOnMount = true } = {}) {
  const [user, setUser] = useState(getStoredUser);
  const [loading, setLoading] = useState(refreshOnMount);
  const [error, setError] = useState(null);

  const loadProfile = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const profile = await fetchProfile();
      setUser(profile);
      return profile;
    } catch (err) {
      setError(err.response?.data?.message || "Failed to load profile");
      throw err;
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    if (!refreshOnMount) return;
    loadProfile().catch(() => {});
  }, [loadProfile, refreshOnMount]);

  useEffect(() => {
    const onUpdate = (e) => setUser(e.detail);
    window.addEventListener("profile-updated", onUpdate);
    return () => window.removeEventListener("profile-updated", onUpdate);
  }, []);

  const updateLocalUser = useCallback((profile) => {
    saveUserProfile(profile);
    setUser(profile);
  }, []);

  return { user, loading, error, loadProfile, updateLocalUser, setUser };
}
