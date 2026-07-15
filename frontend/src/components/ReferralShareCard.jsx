import { useState } from "react";
import { Copy, Check, Share2 } from "lucide-react";

/**
 * Shows the user's referral code + invite link for sharing (15% off for friends).
 */
function ReferralShareCard({ referralCode, compact = false }) {
  const [copied, setCopied] = useState("");

  if (!referralCode) return null;

  const inviteUrl = `${window.location.origin}/register?ref=${encodeURIComponent(referralCode)}`;

  const copy = async (value, key) => {
    try {
      await navigator.clipboard.writeText(value);
      setCopied(key);
      setTimeout(() => setCopied(""), 1800);
    } catch {
      /* ignore */
    }
  };

  const share = async () => {
    const text =
      `Join me on InterviewAI for AI mock interviews. Use my referral code ${referralCode} for 15% off any plan:\n${inviteUrl}`;
    try {
      if (navigator.share) {
        await navigator.share({ title: "InterviewAI invitation", text, url: inviteUrl });
      } else {
        await copy(text, "share");
      }
    } catch {
      /* user cancelled share */
    }
  };

  return (
    <div className={`referral-share-card${compact ? " compact" : ""}`}>
      <div className="referral-share-head">
        <Share2 size={18} />
        <div>
          <strong>Invite friends — they get 15% off</strong>
          <p>Share your code. When they sign up with it, they get 15% off all plans.</p>
        </div>
      </div>

      <div className="referral-code-row">
        <span className="referral-code-label">Your code</span>
        <code className="referral-code-value">{referralCode}</code>
        <button type="button" className="referral-copy-btn" onClick={() => copy(referralCode, "code")}>
          {copied === "code" ? <Check size={14} /> : <Copy size={14} />}
          {copied === "code" ? "Copied" : "Copy"}
        </button>
      </div>

      <div className="referral-link-row">
        <input className="referral-link-input" readOnly value={inviteUrl} aria-label="Invite link" />
        <button type="button" className="referral-copy-btn" onClick={() => copy(inviteUrl, "link")}>
          {copied === "link" ? <Check size={14} /> : <Copy size={14} />}
          {copied === "link" ? "Copied" : "Copy link"}
        </button>
        <button type="button" className="referral-share-btn" onClick={share}>
          Share
        </button>
      </div>
    </div>
  );
}

export default ReferralShareCard;
