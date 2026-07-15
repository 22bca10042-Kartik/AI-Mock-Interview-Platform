package com.interview.backend.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * Free-plan usage tied to a browser/device so new emails on the same device
 * cannot reset monthly free quotas.
 */
@Entity
@Table(name = "device_quota_ledger")
public class DeviceQuotaLedger {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 64)
    private String deviceHash;

    private Integer textInterviewsUsed = 0;
    private Integer codingSessionsUsed = 0;
    private Integer resumeScansUsed = 0;
    private Integer videoInterviewsUsed = 0;

    private LocalDateTime usagePeriodStart;

    private Integer accountsRegistered = 0;

    private LocalDateTime updatedAt;

    @PrePersist
    @PreUpdate
    protected void touch() {
        updatedAt = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public String getDeviceHash() {
        return deviceHash;
    }

    public void setDeviceHash(String deviceHash) {
        this.deviceHash = deviceHash;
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

    public LocalDateTime getUsagePeriodStart() {
        return usagePeriodStart;
    }

    public void setUsagePeriodStart(LocalDateTime usagePeriodStart) {
        this.usagePeriodStart = usagePeriodStart;
    }

    public int getAccountsRegistered() {
        return accountsRegistered == null ? 0 : accountsRegistered;
    }

    public void setAccountsRegistered(Integer accountsRegistered) {
        this.accountsRegistered = accountsRegistered;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }
}
