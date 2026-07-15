package com.interview.backend.service;

import com.interview.backend.entity.PaymentRecord;
import com.interview.backend.entity.UsageLedger;
import com.interview.backend.entity.User;
import com.interview.backend.exception.PlanLimitException;
import com.interview.backend.plan.PlanFeature;
import com.interview.backend.repository.PaymentRecordRepository;
import com.interview.backend.repository.UsageLedgerRepository;
import com.interview.backend.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
public class PlanService {

    /** Free Starter monthly quotas — after limit, feature is blocked until next month or Pro. */
    public static final int FREE_TEXT_LIMIT = 2;
    public static final int FREE_CODING_LIMIT = 1;
    public static final int FREE_RESUME_LIMIT = 1;
    public static final int FREE_VIDEO_LIMIT = 0;
    /** Max questions Free users may request per text / coding session. */
    public static final int FREE_TEXT_MAX_QUESTIONS = 3;
    public static final int FREE_CODING_MAX_QUESTIONS = 2;

    /** Top-tier / FAANG-style companies blocked on Free for text + coding practice. */
    private static final List<String> TOP_TIER_COMPANIES = List.of(
            "google", "alphabet",
            "amazon", "aws",
            "microsoft",
            "meta", "facebook",
            "apple",
            "netflix",
            "adobe",
            "uber",
            "linkedin",
            "oracle",
            "salesforce",
            "nvidia",
            "openai",
            "bloomberg",
            "goldman sachs", "goldmansachs",
            "morgan stanley",
            "jp morgan", "jpmorgan", "j.p. morgan"
    );

    @Value("${app.owner.email:}")
    private String ownerEmail;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private UsageLedgerRepository usageLedgerRepository;

    @Autowired
    private DeviceQuotaService deviceQuotaService;

    @Autowired
    private PaymentRecordRepository paymentRecordRepository;

    /**
     * Paid plan chosen at signup but UTR not submitted yet — block site access until payment step finishes.
     */
    public boolean needsPaymentSetup(User user) {
        if (user == null || isOwner(user.getEmail()) || isPro(user)) {
            return false;
        }
        String pref = user.getPreferredPlan() == null ? "FREE" : user.getPreferredPlan().trim().toUpperCase(Locale.ROOT);
        if ("FREE".equals(pref) || "VIDEO_PACK_5".equals(pref) || pref.isBlank()) {
            return false;
        }
        String email = user.getEmail().trim().toLowerCase(Locale.ROOT);
        List<PaymentRecord> done = paymentRecordRepository.findByEmailIgnoreCaseAndStatusInOrderByCreatedAtDesc(
                email, List.of("UPI_SUBMITTED", "PAID"));
        return done.isEmpty();
    }

    public boolean isOwner(String email) {
        if (email == null || ownerEmail == null || ownerEmail.isBlank()) return false;
        return email.trim().equalsIgnoreCase(ownerEmail.trim());
    }

    /** Every user must have a unique shareable referral code. */
    @Transactional
    public String ensureReferralCode(User user) {
        if (user == null) return null;
        if (user.getReferralCode() != null && !user.getReferralCode().isBlank()) {
            return user.getReferralCode();
        }
        for (int i = 0; i < 12; i++) {
            String code = UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase(Locale.ROOT);
            if (userRepository.findByReferralCodeIgnoreCase(code).isEmpty()) {
                user.setReferralCode(code);
                userRepository.save(user);
                return code;
            }
        }
        String fallback = UUID.randomUUID().toString().replace("-", "").substring(0, 10).toUpperCase(Locale.ROOT);
        user.setReferralCode(fallback);
        userRepository.save(user);
        return fallback;
    }

    public boolean isPro(User user) {
        if (user == null) return false;
        if (isOwner(user.getEmail())) return true;
        if (!"PRO".equalsIgnoreCase(user.getPlan())) return false;
        if (user.getPlanExpiresAt() == null) return true;
        return user.getPlanExpiresAt().isAfter(LocalDateTime.now());
    }

    /** Persist usage/plan against email so delete + re-register cannot reset free quotas. */
    @Transactional
    public void syncLedger(User user) {
        if (user == null || user.getEmail() == null) return;
        String email = user.getEmail().trim().toLowerCase(Locale.ROOT);
        UsageLedger ledger = usageLedgerRepository.findByEmailIgnoreCase(email)
                .orElseGet(UsageLedger::new);
        ledger.setEmail(email);
        ledger.setTextInterviewsUsed(user.getTextInterviewsUsed());
        ledger.setCodingSessionsUsed(user.getCodingSessionsUsed());
        ledger.setResumeScansUsed(user.getResumeScansUsed());
        ledger.setVideoInterviewsUsed(user.getVideoInterviewsUsed());
        ledger.setVideoCredits(user.getVideoCredits());
        ledger.setUsagePeriodStart(user.getUsagePeriodStart());
        ledger.setPlan(user.getPlan() != null ? user.getPlan() : "FREE");
        ledger.setPlanExpiresAt(user.getPlanExpiresAt());
        usageLedgerRepository.save(ledger);
        deviceQuotaService.syncFromUser(user);
    }

    /** Link browser/device and inherit any free usage already consumed on this device. */
    @Transactional
    public void bindDevice(User user, String rawDeviceId, boolean newRegistration) {
        deviceQuotaService.bindAndMerge(user, rawDeviceId, newRegistration);
    }

    public boolean deviceFreeTierAlreadyUsed(String rawDeviceId) {
        return deviceQuotaService.deviceAlreadyUsedFreeTier(rawDeviceId);
    }

    /** Apply saved ledger onto a newly created (or re-created) account. */
    @Transactional
    public void restoreFromLedger(User user) {
        if (user == null || user.getEmail() == null) return;
        if (isOwner(user.getEmail())) {
            user.setPlan("PRO");
            user.setPlanExpiresAt(null);
            return;
        }
        String email = user.getEmail().trim().toLowerCase(Locale.ROOT);
        usageLedgerRepository.findByEmailIgnoreCase(email).ifPresent(ledger -> {
            LocalDateTime periodStart = ledger.getUsagePeriodStart();
            boolean periodExpired = periodStart == null
                    || periodStart.plusMonths(1).isBefore(LocalDateTime.now());
            if (periodExpired) {
                user.setUsagePeriodStart(LocalDateTime.now());
                user.setTextInterviewsUsed(0);
                user.setCodingSessionsUsed(0);
                user.setResumeScansUsed(0);
                user.setVideoInterviewsUsed(0);
            } else {
                user.setUsagePeriodStart(periodStart);
                user.setTextInterviewsUsed(ledger.getTextInterviewsUsed());
                user.setCodingSessionsUsed(ledger.getCodingSessionsUsed());
                user.setResumeScansUsed(ledger.getResumeScansUsed());
                user.setVideoInterviewsUsed(ledger.getVideoInterviewsUsed());
            }
            user.setVideoCredits(ledger.getVideoCredits());

            // Never restore Pro after delete — user must pay + get owner approval again.
            // Free-plan usage quotas ARE restored so they cannot reset free limits.
            user.setPlan("FREE");
            user.setPlanExpiresAt(null);
        });
    }

    /** On account delete: keep free usage on ledger, strip Pro so it cannot transfer. */
    @Transactional
    public void revokeProOnLedger(String email) {
        if (email == null || email.isBlank()) return;
        String normalized = email.trim().toLowerCase(Locale.ROOT);
        usageLedgerRepository.findByEmailIgnoreCase(normalized).ifPresent(ledger -> {
            ledger.setPlan("FREE");
            ledger.setPlanExpiresAt(null);
            usageLedgerRepository.save(ledger);
        });
    }

    @Transactional
    public User requireAndConsume(String email, PlanFeature feature) {
        User user = userRepository.findByEmail(email.trim().toLowerCase(Locale.ROOT))
                .or(() -> userRepository.findByEmail(email.trim()))
                .orElseThrow(() -> new PlanLimitException(
                        "User not found. Please log in again.",
                        "/pricing"
                ));

        resetUsagePeriodIfNeeded(user);

        if (isPro(user)) {
            if (isOwner(user.getEmail()) && !"PRO".equalsIgnoreCase(user.getPlan())) {
                user.setPlan("PRO");
                user.setPlanExpiresAt(null);
                userRepository.save(user);
            }
            consumeForTracking(user, feature);
            User saved = userRepository.save(user);
            syncLedger(saved);
            return saved;
        }

        switch (feature) {
            case TEXT_INTERVIEW -> {
                if (user.getTextInterviewsUsed() >= FREE_TEXT_LIMIT) {
                    throw limit("Free plan limit reached (" + FREE_TEXT_LIMIT
                            + " text practices this month). Upgrade to Career Pro for unlimited.");
                }
                user.setTextInterviewsUsed(user.getTextInterviewsUsed() + 1);
            }
            case CODING_SESSION -> {
                if (user.getCodingSessionsUsed() >= FREE_CODING_LIMIT) {
                    throw limit("Free plan limit reached (" + FREE_CODING_LIMIT
                            + " coding session this month). Upgrade to Career Pro for unlimited.");
                }
                user.setCodingSessionsUsed(user.getCodingSessionsUsed() + 1);
            }
            case RESUME_ANALYZE -> {
                if (user.getResumeScansUsed() >= FREE_RESUME_LIMIT) {
                    throw limit("Free plan limit reached (" + FREE_RESUME_LIMIT
                            + " resume AI scan this month). Upgrade to Career Pro for unlimited.");
                }
                user.setResumeScansUsed(user.getResumeScansUsed() + 1);
            }
            case RESUME_QUESTIONS -> throw limit(
                    "Resume interview questions are Career Pro only. On Free you can upload and analyze your resume.");
            case VIDEO_INTERVIEW -> {
                if (user.getVideoCredits() > 0) {
                    user.setVideoCredits(user.getVideoCredits() - 1);
                } else {
                    throw limit(
                            "Live Video Interview is not included in Free Starter. Upgrade to Career Pro or buy a Video Pack.");
                }
            }
            case COMPANY_PACK -> throw limit(
                    "Company Interview Pack is included in Career Pro only.");
            default -> throw limit("This feature requires Career Pro.");
        }

        User saved = userRepository.save(user);
        syncLedger(saved);
        return saved;
    }

    public Map<String, Object> statusFor(User user) {
        resetUsagePeriodIfNeeded(user);
        ensureReferralCode(user);
        boolean pro = isPro(user);
        boolean owner = isOwner(user.getEmail());
        int textLeft = pro ? -1 : Math.max(0, FREE_TEXT_LIMIT - user.getTextInterviewsUsed());
        int codingLeft = pro ? -1 : Math.max(0, FREE_CODING_LIMIT - user.getCodingSessionsUsed());
        int resumeLeft = pro ? -1 : Math.max(0, FREE_RESUME_LIMIT - user.getResumeScansUsed());
        boolean canVideo = pro || user.getVideoCredits() > 0;

        Map<String, Object> features = new HashMap<>();
        features.put("dashboard", true);
        features.put("history", true);
        features.put("profile", true);
        features.put("textInterview", pro || textLeft > 0);
        features.put("videoInterview", canVideo);
        features.put("coding", pro || codingLeft > 0);
        features.put("resume", pro || resumeLeft > 0);
        features.put("resumeQuestions", pro);
        features.put("companyPack", pro);
        features.put("pricing", true);

        Map<String, Object> map = new HashMap<>();
        map.put("plan", pro ? "PRO" : "FREE");
        map.put("owner", owner);
        map.put("pro", pro);
        map.put("planExpiresAt", user.getPlanExpiresAt());
        map.put("preferredPlan", user.getPreferredPlan());
        map.put("paymentSetupRequired", needsPaymentSetup(user));
        map.put("referralCode", user.getReferralCode());
        map.put("referralDiscountActive", user.isReferralDiscountActive());
        map.put("videoCredits", user.getVideoCredits());
        map.put("features", features);
        map.put("limits", Map.of(
                "textInterviews", FREE_TEXT_LIMIT,
                "codingSessions", FREE_CODING_LIMIT,
                "resumeScans", FREE_RESUME_LIMIT,
                "videoInterviews", FREE_VIDEO_LIMIT,
                "textMaxQuestions", FREE_TEXT_MAX_QUESTIONS,
                "codingMaxQuestions", FREE_CODING_MAX_QUESTIONS
        ));
        map.put("freeCompanyNote", "Free plan: service companies only — top-tier (Google, Amazon, Meta, etc.) need Pro");
        map.put("used", Map.of(
                "textInterviews", user.getTextInterviewsUsed(),
                "codingSessions", user.getCodingSessionsUsed(),
                "resumeScans", user.getResumeScansUsed(),
                "videoInterviews", user.getVideoInterviewsUsed()
        ));
        map.put("remaining", Map.of(
                "textInterviews", textLeft,
                "codingSessions", codingLeft,
                "resumeScans", resumeLeft,
                "videoInterviews", pro ? -1 : user.getVideoCredits()
        ));
        return map;
    }

    /** Free users may only take up to the given max questions per session. */
    public int clampQuestionCount(User user, int requested, int freeMax) {
        if (requested < 1) {
            throw limit("Please request at least 1 question.");
        }
        if (isPro(user)) {
            return requested;
        }
        if (requested > freeMax) {
            throw limit("Free plan allows up to " + freeMax
                    + " questions per session. Upgrade to Career Pro for more.");
        }
        return requested;
    }

    /** Block FAANG / top-tier company selection on Free for text + coding practice. */
    public void assertCompanyAllowed(User user, String company) {
        if (user == null || isPro(user)) {
            return;
        }
        if (company == null || company.isBlank()) {
            throw limit("Please choose a company.");
        }
        String normalized = company.trim().toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9 ]", " ")
                .replaceAll("\\s+", " ")
                .trim();
        for (String blocked : TOP_TIER_COMPANIES) {
            if (normalized.equals(blocked) || normalized.startsWith(blocked + " ")
                    || normalized.endsWith(" " + blocked) || normalized.contains(" " + blocked + " ")) {
                throw limit(
                        "\"" + company.trim()
                                + "\" is a top-tier company. Free plan supports service companies "
                                + "(TCS, Infosys, Wipro, Flipkart, etc.). Upgrade to Career Pro for Google, Amazon, Meta, and similar.");
            }
        }
    }

    public boolean isTopTierCompany(String company) {
        if (company == null || company.isBlank()) return false;
        String normalized = company.trim().toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9 ]", " ")
                .replaceAll("\\s+", " ")
                .trim();
        for (String blocked : TOP_TIER_COMPANIES) {
            if (normalized.equals(blocked) || normalized.startsWith(blocked + " ")
                    || normalized.endsWith(" " + blocked) || normalized.contains(" " + blocked + " ")) {
                return true;
            }
        }
        return false;
    }

    /** Downgrade user to Free (owner correction / mistaken approval). */
    @Transactional
    public void downgradeToFree(User user) {
        if (user == null || isOwner(user.getEmail())) return;
        user.setPlan("FREE");
        user.setPlanExpiresAt(null);
        userRepository.save(user);
        syncLedger(user);
    }

    @Transactional
    public void activatePro(User user, int months) {
        user.setPlan("PRO");
        LocalDateTime base = user.getPlanExpiresAt() != null && user.getPlanExpiresAt().isAfter(LocalDateTime.now())
                ? user.getPlanExpiresAt()
                : LocalDateTime.now();
        user.setPlanExpiresAt(base.plusMonths(months));
        userRepository.save(user);
        syncLedger(user);
    }

    /** Lifetime Career Pro + Company Pack access (no expiry). */
    @Transactional
    public void activateLifetimePro(User user) {
        user.setPlan("PRO");
        user.setPlanExpiresAt(null);
        userRepository.save(user);
        syncLedger(user);
    }

    @Transactional
    public void addVideoCredits(User user, int credits) {
        user.setVideoCredits(user.getVideoCredits() + credits);
        userRepository.save(user);
        syncLedger(user);
    }

    private void resetUsagePeriodIfNeeded(User user) {
        LocalDateTime start = user.getUsagePeriodStart();
        if (start == null || start.plusMonths(1).isBefore(LocalDateTime.now())) {
            user.setUsagePeriodStart(LocalDateTime.now());
            user.setTextInterviewsUsed(0);
            user.setCodingSessionsUsed(0);
            user.setResumeScansUsed(0);
            user.setVideoInterviewsUsed(0);
            userRepository.save(user);
            syncLedger(user);
        }
    }

    private void consumeForTracking(User user, PlanFeature feature) {
        switch (feature) {
            case TEXT_INTERVIEW -> user.setTextInterviewsUsed(user.getTextInterviewsUsed() + 1);
            case CODING_SESSION -> user.setCodingSessionsUsed(user.getCodingSessionsUsed() + 1);
            case RESUME_ANALYZE -> user.setResumeScansUsed(user.getResumeScansUsed() + 1);
            case VIDEO_INTERVIEW -> user.setVideoInterviewsUsed(user.getVideoInterviewsUsed() + 1);
            default -> { }
        }
    }

    private PlanLimitException limit(String message) {
        return new PlanLimitException(message, "/pricing");
    }
}
