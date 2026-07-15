package com.interview.backend.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "users")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String name;

    @Column(unique = true, length = 40)
    private String username;

    @Column(unique = true)
    private String email;

    private String password;

    private String role;

    private String googleId;

    private String authProvider;

    private String phone;

    /** Own share code, e.g. KAR7XK2P */
    @Column(unique = true, length = 16)
    private String referralCode;

    /** Code entered at signup (referrer's code) */
    @Column(length = 16)
    private String referredByCode;

    /** 15% discount until first paid plan purchase is approved */
    private Boolean referralDiscountActive = false;

    @Column(length = 500)
    private String profilePhotoUrl;

    @Column(length = 1000)
    private String bio;

    private String jobTitle;

    private String location;

    private String linkedinUrl;

    private String githubUrl;

    private String portfolioUrl;

    @Column(length = 500)
    private String skills;

    /** FREE or PRO */
    @Column(length = 20)
    private String plan = "FREE";

    private LocalDateTime planExpiresAt;

    private LocalDateTime usagePeriodStart;

    private Integer textInterviewsUsed = 0;

    private Integer codingSessionsUsed = 0;

    private Integer resumeScansUsed = 0;

    private Integer videoInterviewsUsed = 0;

    /** Extra video sessions purchased as a pack (not monthly reset) */
    private Integer videoCredits = 0;

    /** Plan chosen at signup: FREE | PRO_MONTHLY | PRO_YEARLY */
    @Column(length = 40)
    private String preferredPlan = "FREE";

    /** Hashed browser/device id — shared free quotas per device. */
    @Column(length = 64)
    private String deviceHash;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getReferralCode() {
        return referralCode;
    }

    public void setReferralCode(String referralCode) {
        this.referralCode = referralCode;
    }

    public String getReferredByCode() {
        return referredByCode;
    }

    public void setReferredByCode(String referredByCode) {
        this.referredByCode = referredByCode;
    }

    public boolean isReferralDiscountActive() {
        return Boolean.TRUE.equals(referralDiscountActive);
    }

    public void setReferralDiscountActive(Boolean referralDiscountActive) {
        this.referralDiscountActive = referralDiscountActive;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public String getRole() {
        return role;
    }

    public void setRole(String role) {
        this.role = role;
    }

    public String getGoogleId() {
        return googleId;
    }

    public void setGoogleId(String googleId) {
        this.googleId = googleId;
    }

    public String getAuthProvider() {
        return authProvider;
    }

    public void setAuthProvider(String authProvider) {
        this.authProvider = authProvider;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public String getProfilePhotoUrl() {
        return profilePhotoUrl;
    }

    public void setProfilePhotoUrl(String profilePhotoUrl) {
        this.profilePhotoUrl = profilePhotoUrl;
    }

    public String getBio() {
        return bio;
    }

    public void setBio(String bio) {
        this.bio = bio;
    }

    public String getJobTitle() {
        return jobTitle;
    }

    public void setJobTitle(String jobTitle) {
        this.jobTitle = jobTitle;
    }

    public String getLocation() {
        return location;
    }

    public void setLocation(String location) {
        this.location = location;
    }

    public String getLinkedinUrl() {
        return linkedinUrl;
    }

    public void setLinkedinUrl(String linkedinUrl) {
        this.linkedinUrl = linkedinUrl;
    }

    public String getGithubUrl() {
        return githubUrl;
    }

    public void setGithubUrl(String githubUrl) {
        this.githubUrl = githubUrl;
    }

    public String getPortfolioUrl() {
        return portfolioUrl;
    }

    public void setPortfolioUrl(String portfolioUrl) {
        this.portfolioUrl = portfolioUrl;
    }

    public String getSkills() {
        return skills;
    }

    public void setSkills(String skills) {
        this.skills = skills;
    }

    public String getPlan() {
        return plan;
    }

    public void setPlan(String plan) {
        this.plan = plan;
    }

    public LocalDateTime getPlanExpiresAt() {
        return planExpiresAt;
    }

    public void setPlanExpiresAt(LocalDateTime planExpiresAt) {
        this.planExpiresAt = planExpiresAt;
    }

    public LocalDateTime getUsagePeriodStart() {
        return usagePeriodStart;
    }

    public void setUsagePeriodStart(LocalDateTime usagePeriodStart) {
        this.usagePeriodStart = usagePeriodStart;
    }

    public Integer getTextInterviewsUsed() {
        return textInterviewsUsed == null ? 0 : textInterviewsUsed;
    }

    public void setTextInterviewsUsed(Integer textInterviewsUsed) {
        this.textInterviewsUsed = textInterviewsUsed;
    }

    public Integer getCodingSessionsUsed() {
        return codingSessionsUsed == null ? 0 : codingSessionsUsed;
    }

    public void setCodingSessionsUsed(Integer codingSessionsUsed) {
        this.codingSessionsUsed = codingSessionsUsed;
    }

    public Integer getResumeScansUsed() {
        return resumeScansUsed == null ? 0 : resumeScansUsed;
    }

    public void setResumeScansUsed(Integer resumeScansUsed) {
        this.resumeScansUsed = resumeScansUsed;
    }

    public Integer getVideoInterviewsUsed() {
        return videoInterviewsUsed == null ? 0 : videoInterviewsUsed;
    }

    public void setVideoInterviewsUsed(Integer videoInterviewsUsed) {
        this.videoInterviewsUsed = videoInterviewsUsed;
    }

    public Integer getVideoCredits() {
        return videoCredits == null ? 0 : videoCredits;
    }

    public void setVideoCredits(Integer videoCredits) {
        this.videoCredits = videoCredits;
    }

    public String getPreferredPlan() {
        return preferredPlan;
    }

    public void setPreferredPlan(String preferredPlan) {
        this.preferredPlan = preferredPlan;
    }

    public String getDeviceHash() {
        return deviceHash;
    }

    public void setDeviceHash(String deviceHash) {
        this.deviceHash = deviceHash;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }
}
