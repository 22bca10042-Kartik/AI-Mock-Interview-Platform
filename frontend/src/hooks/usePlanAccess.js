import { useEffect, useState, useCallback } from "react";
import { fetchBillingStatus } from "../services/billingService";
import { getStoredUser, saveUserProfile } from "../services/userService";

const DEFAULT_FEATURES = {
  dashboard: true,
  history: true,
  profile: true,
  textInterview: false,
  videoInterview: false,
  coding: false,
  resume: false,
  resumeQuestions: false,
  companyPack: false,
  pricing: true,
};

/**
 * Central plan access for UI locks.
 * Owner accounts always get full access from the API (`user.owner`).
 */
export function usePlanAccess() {
  const stored = getStoredUser();
  const [status, setStatus] = useState(() => {
    if (stored?.planStatus) return stored.planStatus;
    if (stored?.owner || stored?.pro) {
      return {
        pro: true,
        owner: !!stored.owner,
        plan: "PRO",
        features: Object.fromEntries(Object.keys(DEFAULT_FEATURES).map((k) => [k, true])),
      };
    }
    return null;
  });
  const [loading, setLoading] = useState(true);

  const refresh = useCallback(async () => {
    try {
      const s = await fetchBillingStatus();
      setStatus(s);
      const user = getStoredUser() || {};
      const merged = {
        ...user,
        plan: s.plan,
        pro: s.pro,
        owner: s.owner,
        planStatus: s,
        features: s.features,
        referralCode: s.referralCode || user.referralCode,
        referralDiscountActive: !!s.referralDiscountActive,
      };
      saveUserProfile(merged);
      window.dispatchEvent(new CustomEvent("profile-updated", { detail: merged }));
    } catch {
      const user = getStoredUser();
      if (user?.owner || user?.pro) {
        setStatus({
          pro: true,
          owner: !!user.owner,
          plan: "PRO",
          features: Object.fromEntries(Object.keys(DEFAULT_FEATURES).map((k) => [k, true])),
        });
      }
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    refresh();
  }, [refresh]);

  useEffect(() => {
    const onFocus = () => refresh();
    const onLimit = () => refresh();
    window.addEventListener("focus", onFocus);
    window.addEventListener("plan-limit-reached", onLimit);
    return () => {
      window.removeEventListener("focus", onFocus);
      window.removeEventListener("plan-limit-reached", onLimit);
    };
  }, [refresh]);

  const features = status?.features || DEFAULT_FEATURES;
  const isProUser = !!(status?.owner || status?.pro);

  return {
    loading,
    status,
    refresh,
    pro: !!status?.pro,
    owner: !!status?.owner,
    features,
    remaining: status?.remaining || null,
    limits: status?.limits || null,
    can: (key) => {
      if (isProUser) {
        return [
          "textInterview",
          "videoInterview",
          "coding",
          "resume",
          "resumeQuestions",
          "companyPack",
          "dashboard",
          "history",
          "profile",
          "pricing",
        ].includes(key);
      }
      // While plan status is loading, avoid false "quota used" locks
      if (loading) return true;
      return !!features[key];
    },
  };
}

export const FEATURE_LABELS = {
  textInterview: "Text Practice",
  videoInterview: "Live Video Interview",
  coding: "Coding Round",
  resume: "Resume AI Scan",
  resumeQuestions: "Resume Interview Questions",
  companyPack: "Company Interview Pack",
};
