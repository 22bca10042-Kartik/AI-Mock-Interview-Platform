import { useState, useEffect, useRef } from "react";
import { useNavigate, useSearchParams } from "react-router-dom";
import AppLayout from "../components/AppLayout";
import ReferralShareCard from "../components/ReferralShareCard";
import { useProfile } from "../hooks/useProfile";
import {
  changePassword,
  deleteAccount,
  getPhotoUrl,
  removeProfilePhoto,
  updateProfile,
  uploadProfilePhoto,
} from "../services/userService";
import {
  User,
  Briefcase,
  Shield,
  Camera,
  Trash2,
  Save,
  MapPin,
  Phone,
  Link as LinkIcon,
  Code2,
  Link2,
  Globe,
  Lock,
  CheckCircle2,
  AlertCircle,
} from "lucide-react";

const TABS = [
  { id: "personal", label: "Personal", icon: User },
  { id: "professional", label: "Professional", icon: Briefcase },
  { id: "security", label: "Security", icon: Shield },
];

function Profile() {
  const navigate = useNavigate();
  const { user, loading, error, loadProfile } = useProfile();
  const [searchParams] = useSearchParams();
  const [activeTab, setActiveTab] = useState("personal");
  const [saving, setSaving] = useState(false);
  const [message, setMessage] = useState(null);
  const [formError, setFormError] = useState(null);
  const [deletePassword, setDeletePassword] = useState("");
  const [deleting, setDeleting] = useState(false);
  const fileInputRef = useRef(null);

  useEffect(() => {
    const tab = searchParams.get("tab");
    if (tab && TABS.some((t) => t.id === tab)) {
      setActiveTab(tab);
    }
  }, [searchParams]);

  const [personalForm, setPersonalForm] = useState({
    name: "",
    phone: "",
    location: "",
    bio: "",
  });

  const [professionalForm, setProfessionalForm] = useState({
    jobTitle: "",
    linkedinUrl: "",
    githubUrl: "",
    portfolioUrl: "",
    skillsInput: "",
  });

  const [passwordForm, setPasswordForm] = useState({
    currentPassword: "",
    newPassword: "",
    confirmPassword: "",
  });

  useEffect(() => {
    if (!user) return;
    setPersonalForm({
      name: user.name || "",
      phone: user.phone || "",
      location: user.location || "",
      bio: user.bio || "",
    });
    setProfessionalForm({
      jobTitle: user.jobTitle || "",
      linkedinUrl: user.linkedinUrl || "",
      githubUrl: user.githubUrl || "",
      portfolioUrl: user.portfolioUrl || "",
      skillsInput: (user.skills || []).join(", "),
    });
  }, [user]);

  const showMessage = (text, isError = false) => {
    setMessage({ text, isError });
    setTimeout(() => setMessage(null), 4000);
  };

  const handlePhotoSelect = async (e) => {
    const file = e.target.files?.[0];
    if (!file) return;

    setSaving(true);
    setFormError(null);
    try {
      await uploadProfilePhoto(file);
      showMessage("Profile photo updated");
    } catch (err) {
      const msg = err.response?.data?.message || "Failed to upload photo";
      setFormError(msg);
    } finally {
      setSaving(false);
      if (fileInputRef.current) fileInputRef.current.value = "";
    }
  };

  const handleRemovePhoto = async () => {
    if (!window.confirm("Remove your profile photo?")) return;
    setSaving(true);
    try {
      await removeProfilePhoto();
      showMessage("Profile photo removed");
    } catch {
      setFormError("Failed to remove photo");
    } finally {
      setSaving(false);
    }
  };

  const handleSavePersonal = async (e) => {
    e.preventDefault();
    setSaving(true);
    setFormError(null);
    try {
      await updateProfile(personalForm);
      showMessage("Personal information saved");
    } catch (err) {
      const data = err.response?.data;
      setFormError(
        typeof data === "object"
          ? Object.values(data).join(", ") || data.message
          : "Failed to save changes"
      );
    } finally {
      setSaving(false);
    }
  };

  const handleSaveProfessional = async (e) => {
    e.preventDefault();
    setSaving(true);
    setFormError(null);
    try {
      const skills = professionalForm.skillsInput
        .split(",")
        .map((s) => s.trim())
        .filter(Boolean);

      await updateProfile({
        jobTitle: professionalForm.jobTitle,
        linkedinUrl: professionalForm.linkedinUrl,
        githubUrl: professionalForm.githubUrl,
        portfolioUrl: professionalForm.portfolioUrl,
        skills,
      });
      showMessage("Professional details saved");
    } catch (err) {
      const data = err.response?.data;
      setFormError(
        typeof data === "object"
          ? Object.values(data).join(", ") || data.message
          : "Failed to save changes"
      );
    } finally {
      setSaving(false);
    }
  };

  const handleChangePassword = async (e) => {
    e.preventDefault();
    setFormError(null);

    if (passwordForm.newPassword !== passwordForm.confirmPassword) {
      setFormError("New passwords do not match");
      return;
    }

    if (passwordForm.newPassword.length < 8) {
      setFormError("New password must be at least 8 characters");
      return;
    }

    setSaving(true);
    try {
      await changePassword(
        passwordForm.currentPassword,
        passwordForm.newPassword
      );
      setPasswordForm({
        currentPassword: "",
        newPassword: "",
        confirmPassword: "",
      });
      showMessage("Password changed successfully");
    } catch (err) {
      setFormError(err.response?.data?.message || "Failed to change password");
    } finally {
      setSaving(false);
    }
  };

  const photoUrl = getPhotoUrl(user?.profilePhotoUrl);
  const completion = user?.profileCompletion ?? 0;
  const isLocalAccount = user?.authProvider === "LOCAL";

  if (loading && !user) {
    return (
      <AppLayout wide>
        <div className="profile-loading">Loading your profile...</div>
      </AppLayout>
    );
  }

  return (
    <AppLayout wide>
      <div className="profile-page">
        {message && (
          <div className={`profile-toast ${message.isError ? "error" : "success"}`}>
            {message.isError ? <AlertCircle size={18} /> : <CheckCircle2 size={18} />}
            {message.text}
          </div>
        )}

        <div className="profile-header-card">
          <div className="profile-avatar-section">
            <div className="profile-avatar-wrap">
              {photoUrl ? (
                <img src={photoUrl} alt="Profile" className="profile-avatar-img" />
              ) : (
                <div className="profile-avatar-placeholder">
                  {(user?.name?.[0] || user?.email?.[0] || "U").toUpperCase()}
                </div>
              )}
              <button
                type="button"
                className="profile-avatar-edit"
                onClick={() => fileInputRef.current?.click()}
                disabled={saving}
                title="Change photo"
                aria-label="Change photo"
              >
                <Camera size={16} color="#ffffff" strokeWidth={2.25} />
              </button>
              <input
                ref={fileInputRef}
                type="file"
                accept="image/*"
                hidden
                onChange={handlePhotoSelect}
              />
            </div>
            <div className="profile-avatar-actions">
              <button
                type="button"
                className="btn-ghost-sm"
                onClick={() => fileInputRef.current?.click()}
                disabled={saving}
              >
                Upload photo
              </button>
              {photoUrl && (
                <button
                  type="button"
                  className="btn-danger-ghost-sm"
                  onClick={handleRemovePhoto}
                  disabled={saving}
                >
                  <Trash2 size={14} />
                  Remove
                </button>
              )}
            </div>
          </div>

          <div className="profile-header-info">
            <h1>{user?.name || "Your Profile"}</h1>
            <p className="profile-email">{user?.email}</p>
            {user?.username && (
              <p className="profile-subtitle">@{user.username}</p>
            )}
            {user?.jobTitle && (
              <p className="profile-subtitle">
                <Briefcase size={15} />
                {user.jobTitle}
                {user.location && (
                  <>
                    <span className="profile-dot">·</span>
                    <MapPin size={15} />
                    {user.location}
                  </>
                )}
              </p>
            )}
            <div className="profile-meta">
              <span className="profile-badge">{user?.role || "STUDENT"}</span>
              <span className="profile-badge muted">
                {user?.authProvider === "GOOGLE" ? "Google account" : "Email account"}
              </span>
              {(user?.referralCode || user?.planStatus?.referralCode) && (
                <span className="profile-badge">
                  Code: {user.referralCode || user.planStatus.referralCode}
                </span>
              )}
              {user?.createdAt && (
                <span className="profile-member-since">
                  Member since {new Date(user.createdAt).toLocaleDateString()}
                </span>
              )}
            </div>
          </div>

          <div className="profile-completion">
            <div className="profile-completion-label">
              <span>Profile completion</span>
              <strong>{completion}%</strong>
            </div>
            <div className="profile-completion-bar">
              <div
                className="profile-completion-fill"
                style={{ width: `${completion}%` }}
              />
            </div>
            {completion < 100 && (
              <p className="profile-completion-hint">
                Complete your profile to get better AI interview recommendations.
              </p>
            )}
          </div>
        </div>

        <section className="profile-referral-section">
          <h2 className="profile-referral-title">Your referral code</h2>
          <p className="profile-referral-desc">
            Share this code or invite link. Friends who sign up with it get 15% off all plans.
          </p>
          <ReferralShareCard
            referralCode={user?.referralCode || user?.planStatus?.referralCode}
          />
        </section>
        {error && (
          <div className="profile-error-banner">
            {error}
            <button type="button" onClick={() => loadProfile()}>
              Retry
            </button>
          </div>
        )}

        <div className="profile-layout">
          <nav className="profile-tabs">
            {TABS.map(({ id, label, icon: Icon }) => (
              <button
                key={id}
                type="button"
                className={`profile-tab${activeTab === id ? " active" : ""}`}
                onClick={() => {
                  setActiveTab(id);
                  setFormError(null);
                }}
              >
                <Icon size={18} />
                {label}
              </button>
            ))}
          </nav>

          <div className="profile-content">
            {formError && (
              <div className="profile-form-error">
                <AlertCircle size={16} />
                {formError}
              </div>
            )}

            {activeTab === "personal" && (
              <form className="profile-form" onSubmit={handleSavePersonal}>
                <h2>Personal information</h2>
                <p className="profile-section-desc">
                  Update your name and contact details used across the platform.
                </p>

                <div className="profile-form-grid">
                  <div className="form-group">
                    <label className="form-label" htmlFor="name">
                      Full name
                    </label>
                    <input
                      id="name"
                      value={personalForm.name}
                      onChange={(e) =>
                        setPersonalForm({ ...personalForm, name: e.target.value })
                      }
                      placeholder="Your full name"
                      required
                    />
                  </div>

                  <div className="form-group">
                    <label className="form-label" htmlFor="phone">
                      <Phone size={14} /> Phone number
                    </label>
                    <input
                      id="phone"
                      type="tel"
                      value={personalForm.phone}
                      onChange={(e) =>
                        setPersonalForm({ ...personalForm, phone: e.target.value })
                      }
                      placeholder="+1 555 000 0000"
                    />
                  </div>

                  <div className="form-group">
                    <label className="form-label" htmlFor="location">
                      <MapPin size={14} /> Location
                    </label>
                    <input
                      id="location"
                      value={personalForm.location}
                      onChange={(e) =>
                        setPersonalForm({
                          ...personalForm,
                          location: e.target.value,
                        })
                      }
                      placeholder="City, Country"
                    />
                  </div>

                  <div className="form-group form-group-full">
                    <label className="form-label" htmlFor="email-readonly">
                      Email address
                    </label>
                    <input
                      id="email-readonly"
                      value={user?.email || ""}
                      disabled
                      className="input-disabled"
                    />
                    <span className="form-hint">Email cannot be changed</span>
                  </div>

                  <div className="form-group form-group-full">
                    <label className="form-label" htmlFor="bio">
                      Bio
                    </label>
                    <textarea
                      id="bio"
                      rows={4}
                      value={personalForm.bio}
                      onChange={(e) =>
                        setPersonalForm({ ...personalForm, bio: e.target.value })
                      }
                      placeholder="Tell us about yourself, your goals, and experience..."
                      maxLength={1000}
                    />
                    <span className="form-hint">
                      {personalForm.bio.length}/1000 characters
                    </span>
                  </div>
                </div>

                <button type="submit" className="btn-primary" disabled={saving}>
                  <Save size={16} />
                  {saving ? "Saving..." : "Save changes"}
                </button>
              </form>
            )}

            {activeTab === "professional" && (
              <form className="profile-form" onSubmit={handleSaveProfessional}>
                <h2>Professional details</h2>
                <p className="profile-section-desc">
                  Help AI tailor interviews to your target role and skill set.
                </p>

                <div className="profile-form-grid">
                  <div className="form-group form-group-full">
                    <label className="form-label" htmlFor="jobTitle">
                      <Briefcase size={14} /> Job title / Target role
                    </label>
                    <input
                      id="jobTitle"
                      value={professionalForm.jobTitle}
                      onChange={(e) =>
                        setProfessionalForm({
                          ...professionalForm,
                          jobTitle: e.target.value,
                        })
                      }
                      placeholder="e.g. Software Engineer, Data Analyst"
                    />
                  </div>

                  <div className="form-group">
                    <label className="form-label" htmlFor="linkedin">
                      <Link2 size={14} /> LinkedIn
                    </label>
                    <input
                      id="linkedin"
                      value={professionalForm.linkedinUrl}
                      onChange={(e) =>
                        setProfessionalForm({
                          ...professionalForm,
                          linkedinUrl: e.target.value,
                        })
                      }
                      placeholder="linkedin.com/in/username"
                    />
                  </div>

                  <div className="form-group">
                    <label className="form-label" htmlFor="github">
                      <Code2 size={14} /> GitHub
                    </label>
                    <input
                      id="github"
                      value={professionalForm.githubUrl}
                      onChange={(e) =>
                        setProfessionalForm({
                          ...professionalForm,
                          githubUrl: e.target.value,
                        })
                      }
                      placeholder="github.com/username"
                    />
                  </div>

                  <div className="form-group form-group-full">
                    <label className="form-label" htmlFor="portfolio">
                      <Globe size={14} /> Portfolio / Website
                    </label>
                    <input
                      id="portfolio"
                      value={professionalForm.portfolioUrl}
                      onChange={(e) =>
                        setProfessionalForm({
                          ...professionalForm,
                          portfolioUrl: e.target.value,
                        })
                      }
                      placeholder="yourportfolio.com"
                    />
                  </div>

                  <div className="form-group form-group-full">
                    <label className="form-label" htmlFor="skills">
                      <LinkIcon size={14} /> Skills
                    </label>
                    <input
                      id="skills"
                      value={professionalForm.skillsInput}
                      onChange={(e) =>
                        setProfessionalForm({
                          ...professionalForm,
                          skillsInput: e.target.value,
                        })
                      }
                      placeholder="Java, React, System Design, SQL (comma separated)"
                    />
                    {user?.skills?.length > 0 && (
                      <div className="skill-tags">
                        {user.skills.map((skill) => (
                          <span key={skill} className="skill-tag">
                            {skill}
                          </span>
                        ))}
                      </div>
                    )}
                  </div>
                </div>

                <button type="submit" className="btn-primary" disabled={saving}>
                  <Save size={16} />
                  {saving ? "Saving..." : "Save changes"}
                </button>
              </form>
            )}

            {activeTab === "security" && (
              <div className="profile-form">
                <h2>Security</h2>
                <p className="profile-section-desc">
                  Manage your password and account security settings.
                </p>

                {isLocalAccount ? (
                  <form onSubmit={handleChangePassword} className="password-form">
                    <div className="form-group">
                      <label className="form-label" htmlFor="currentPassword">
                        <Lock size={14} /> Current password
                      </label>
                      <input
                        id="currentPassword"
                        type="password"
                        value={passwordForm.currentPassword}
                        onChange={(e) =>
                          setPasswordForm({
                            ...passwordForm,
                            currentPassword: e.target.value,
                          })
                        }
                        required
                      />
                    </div>
                    <div className="form-group">
                      <label className="form-label" htmlFor="newPassword">
                        New password
                      </label>
                      <input
                        id="newPassword"
                        type="password"
                        value={passwordForm.newPassword}
                        onChange={(e) =>
                          setPasswordForm({
                            ...passwordForm,
                            newPassword: e.target.value,
                          })
                        }
                        minLength={8}
                        required
                      />
                    </div>
                    <div className="form-group">
                      <label className="form-label" htmlFor="confirmPassword">
                        Confirm new password
                      </label>
                      <input
                        id="confirmPassword"
                        type="password"
                        value={passwordForm.confirmPassword}
                        onChange={(e) =>
                          setPasswordForm({
                            ...passwordForm,
                            confirmPassword: e.target.value,
                          })
                        }
                        minLength={8}
                        required
                      />
                    </div>
                    <button type="submit" className="btn-primary" disabled={saving}>
                      <Lock size={16} />
                      {saving ? "Updating..." : "Change password"}
                    </button>
                  </form>
                ) : (
                  <div className="profile-info-box">
                    <Shield size={20} />
                    <div>
                      <strong>Social login account</strong>
                      <p>
                        You signed in with Google. Password changes are managed
                        through your Google account.
                      </p>
                    </div>
                  </div>
                )}

                <div className="profile-account-info">
                  <h3>Account details</h3>
                  <dl>
                    <div>
                      <dt>Email</dt>
                      <dd>{user?.email}</dd>
                    </div>
                    <div>
                      <dt>Auth provider</dt>
                      <dd>{user?.authProvider || "LOCAL"}</dd>
                    </div>
                    <div>
                      <dt>Role</dt>
                      <dd>{user?.role || "STUDENT"}</dd>
                    </div>
                    {user?.updatedAt && (
                      <div>
                        <dt>Last updated</dt>
                        <dd>{new Date(user.updatedAt).toLocaleString()}</dd>
                      </div>
                    )}
                  </dl>
                </div>

                <div className="profile-danger-zone">
                  <h3>Delete account</h3>
                  <p>
                    Permanently delete your account and all interview history, resumes, and payment records.
                    This cannot be undone.
                  </p>
                  {isLocalAccount && (
                    <div className="form-group">
                      <label className="form-label" htmlFor="deletePassword">
                        Confirm with your password
                      </label>
                      <input
                        id="deletePassword"
                        type="password"
                        value={deletePassword}
                        onChange={(e) => setDeletePassword(e.target.value)}
                        placeholder="Enter current password"
                      />
                    </div>
                  )}
                  <button
                    type="button"
                    className="btn-danger"
                    disabled={deleting || (isLocalAccount && !deletePassword)}
                    onClick={async () => {
                      const ok = window.confirm(
                        "Delete your account permanently? This cannot be undone."
                      );
                      if (!ok) return;
                      setDeleting(true);
                      setFormError(null);
                      try {
                        await deleteAccount(isLocalAccount ? deletePassword : "");
                        localStorage.clear();
                        sessionStorage.clear();
                        navigate("/login");
                      } catch (err) {
                        setFormError(err.response?.data?.message || "Failed to delete account");
                      } finally {
                        setDeleting(false);
                      }
                    }}
                  >
                    <Trash2 size={16} />
                    {deleting ? "Deleting..." : "Delete my account"}
                  </button>
                </div>
              </div>
            )}
          </div>
        </div>
      </div>
    </AppLayout>
  );
}

export default Profile;
