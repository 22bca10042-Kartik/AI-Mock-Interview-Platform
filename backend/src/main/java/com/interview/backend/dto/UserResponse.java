package com.interview.backend.dto;

import com.interview.backend.entity.User;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

public class UserResponse {

    private Long id;
    private String name;
    private String email;
    private String role;
    private String authProvider;
    private String phone;
    private String profilePhotoUrl;
    private String bio;
    private String jobTitle;
    private String location;
    private String linkedinUrl;
    private String githubUrl;
    private String portfolioUrl;
    private List<String> skills;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private int profileCompletion;
    private String plan;
    private boolean pro;
    private boolean owner;
    private String preferredPlan;
    private boolean paymentSetupRequired;
    private Map<String, Object> planStatus;
    private String username;
    private String referralCode;
    private boolean referralDiscountActive;

    public static UserResponse from(User user) {
        UserResponse response = new UserResponse();
        response.id = user.getId();
        response.name = user.getName();
        response.username = user.getUsername();
        response.email = user.getEmail();
        response.role = user.getRole();
        response.authProvider = user.getAuthProvider();
        response.phone = user.getPhone();
        response.profilePhotoUrl = user.getProfilePhotoUrl();
        response.bio = user.getBio();
        response.jobTitle = user.getJobTitle();
        response.location = user.getLocation();
        response.linkedinUrl = user.getLinkedinUrl();
        response.githubUrl = user.getGithubUrl();
        response.portfolioUrl = user.getPortfolioUrl();
        response.skills = parseSkills(user.getSkills());
        response.createdAt = user.getCreatedAt();
        response.updatedAt = user.getUpdatedAt();
        response.profileCompletion = calculateCompletion(user);
        response.plan = user.getPlan() == null ? "FREE" : user.getPlan();
        response.pro = "PRO".equalsIgnoreCase(response.plan);
        response.preferredPlan = user.getPreferredPlan();
        response.referralCode = user.getReferralCode();
        response.referralDiscountActive = user.isReferralDiscountActive();
        return response;
    }

    private static List<String> parseSkills(String skills) {
        if (skills == null || skills.isBlank()) {
            return Collections.emptyList();
        }
        return Arrays.stream(skills.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
    }

    private static int calculateCompletion(User user) {
        int filled = 0;
        int total = 9;

        if (user.getName() != null && !user.getName().isBlank()) filled++;
        if (user.getPhone() != null && !user.getPhone().isBlank()) filled++;
        if (user.getProfilePhotoUrl() != null && !user.getProfilePhotoUrl().isBlank()) filled++;
        if (user.getBio() != null && !user.getBio().isBlank()) filled++;
        if (user.getJobTitle() != null && !user.getJobTitle().isBlank()) filled++;
        if (user.getLocation() != null && !user.getLocation().isBlank()) filled++;
        if (user.getLinkedinUrl() != null && !user.getLinkedinUrl().isBlank()) filled++;
        if (user.getGithubUrl() != null && !user.getGithubUrl().isBlank()) filled++;
        if (user.getSkills() != null && !user.getSkills().isBlank()) filled++;

        return (int) Math.round((filled * 100.0) / total);
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getEmail() {
        return email;
    }

    public String getRole() {
        return role;
    }

    public String getAuthProvider() {
        return authProvider;
    }

    public String getPhone() {
        return phone;
    }

    public String getProfilePhotoUrl() {
        return profilePhotoUrl;
    }

    public String getBio() {
        return bio;
    }

    public String getJobTitle() {
        return jobTitle;
    }

    public String getLocation() {
        return location;
    }

    public String getLinkedinUrl() {
        return linkedinUrl;
    }

    public String getGithubUrl() {
        return githubUrl;
    }

    public String getPortfolioUrl() {
        return portfolioUrl;
    }

    public List<String> getSkills() {
        return skills;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public int getProfileCompletion() {
        return profileCompletion;
    }

    public String getPlan() {
        return plan;
    }

    public boolean isPro() {
        return pro;
    }

    public boolean isOwner() {
        return owner;
    }

    public void setOwner(boolean owner) {
        this.owner = owner;
    }

    public String getUsername() {
        return username;
    }

    public String getReferralCode() {
        return referralCode;
    }

    public boolean isReferralDiscountActive() {
        return referralDiscountActive;
    }

    public String getPreferredPlan() {
        return preferredPlan;
    }

    public void setPreferredPlan(String preferredPlan) {
        this.preferredPlan = preferredPlan;
    }

    public boolean isPaymentSetupRequired() {
        return paymentSetupRequired;
    }

    public void setPaymentSetupRequired(boolean paymentSetupRequired) {
        this.paymentSetupRequired = paymentSetupRequired;
    }

    public Map<String, Object> getPlanStatus() {
        return planStatus;
    }

    public void setPlanStatus(Map<String, Object> planStatus) {
        this.planStatus = planStatus;
        if (planStatus != null) {
            Object p = planStatus.get("plan");
            if (p != null) this.plan = String.valueOf(p);
            this.pro = Boolean.TRUE.equals(planStatus.get("pro"));
            this.owner = Boolean.TRUE.equals(planStatus.get("owner"));
            this.paymentSetupRequired = Boolean.TRUE.equals(planStatus.get("paymentSetupRequired"));
            if (planStatus.get("preferredPlan") != null) {
                this.preferredPlan = String.valueOf(planStatus.get("preferredPlan"));
            }
        }
    }
}
