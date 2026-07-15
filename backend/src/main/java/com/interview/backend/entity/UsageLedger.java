package com.interview.backend.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * Survives account deletion so free-plan quotas (and plan state) cannot be reset
 * by deleting and re-registering with the same email.
 */
@Entity
@Table(name = "usage_ledger")
public class UsageLedger {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 255)
    private String email;

    private Integer textInterviewsUsed = 0;
    private Integer codingSessionsUsed = 0;
    private Integer resumeScansUsed = 0;
    private Integer videoInterviewsUsed = 0;
    private Integer videoCredits = 0;

    private LocalDateTime usagePeriodStart;

    @Column(length = 20)
    private String plan = "FREE";

    private LocalDateTime planExpiresAt;

    private LocalDateTime updatedAt;

    @PrePersist
    @PreUpdate
    protected void touch() {
        updatedAt = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public int getTextInterviewsUsed() {
        return textInterviewsUsed == null ? 0 : textInterviewsUsed;
    }

    public void setTextInterviewsUsed(Integer textInterviewsUsed) {
        this.textInterviewsUsed = textInterviewsUsed;
    }

    public int getCodingSessionsUsed() {
        return codingSessionsUsed == null ? 0 : codingSessionsUsed;
    }

    public void setCodingSessionsUsed(Integer codingSessionsUsed) {
        this.codingSessionsUsed = codingSessionsUsed;
    }

    public int getResumeScansUsed() {
        return resumeScansUsed == null ? 0 : resumeScansUsed;
    }

    public void setResumeScansUsed(Integer resumeScansUsed) {
        this.resumeScansUsed = resumeScansUsed;
    }

    public int getVideoInterviewsUsed() {
        return videoInterviewsUsed == null ? 0 : videoInterviewsUsed;
    }

    public void setVideoInterviewsUsed(Integer videoInterviewsUsed) {
        this.videoInterviewsUsed = videoInterviewsUsed;
    }

    public int getVideoCredits() {
        return videoCredits == null ? 0 : videoCredits;
    }

    public void setVideoCredits(Integer videoCredits) {
        this.videoCredits = videoCredits;
    }

    public LocalDateTime getUsagePeriodStart() {
        return usagePeriodStart;
    }

    public void setUsagePeriodStart(LocalDateTime usagePeriodStart) {
        this.usagePeriodStart = usagePeriodStart;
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

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }
}
