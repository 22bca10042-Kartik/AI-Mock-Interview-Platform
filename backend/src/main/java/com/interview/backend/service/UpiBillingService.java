package com.interview.backend.service;

import com.interview.backend.entity.PaymentRecord;
import com.interview.backend.entity.User;
import com.interview.backend.repository.PaymentRecordRepository;
import com.interview.backend.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * UPI QR: user pays exact amount → submits UTR → owner gets email
 * → owner approves/rejects in app → Pro unlocks only after approval.
 * Customer UI never shows the owner's UPI ID or phone number.
 */
@Service
public class UpiBillingService {

    private static final Logger log = LoggerFactory.getLogger(UpiBillingService.class);

    @Value("${app.upi.id:}")
    private String upiId;

    @Value("${app.upi.payee-name:InterviewAI}")
    private String payeeName;

    @Value("${app.owner.notify-email:}")
    private String ownerNotifyEmail;

    @Value("${app.payment.approve-secret:interviewai-upi-approve}")
    private String approveSecret;

    @Value("${app.public.base-url:http://localhost:8080}")
    private String publicBaseUrl;

    @Value("${app.frontend.base-url:http://localhost:5173}")
    private String frontendBaseUrl;

    @Autowired
    private PlanService planService;

    @Autowired
    private PaymentRecordRepository paymentRecordRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private EmailDeliveryService emailDeliveryService;

    public Map<String, Object> upiConfig() {
        Map<String, Object> m = new HashMap<>();
        // Intentionally omit upiId — QR / deep link only
        m.put("payeeName", payeeName);
        m.put("enabled", upiId != null && !upiId.isBlank());
        return m;
    }

    @Transactional
    public Map<String, Object> startUpiPayment(String email, String planCode) {
        if (planService.isOwner(email)) {
            User user = findUser(email);
            planService.activateLifetimePro(user);
            user.setPreferredPlan(BillingService.PLAN_COMPANY_LIFETIME);
            userRepository.save(user);
            return Map.of(
                    "alreadyPro", true,
                    "message", "Owner account — Pro is free forever. No payment needed."
            );
        }

        // While a UTR is awaiting owner approval, do not allow starting another plan
        Map<String, Object> pending = pendingApprovalForUser(email);
        if (pending != null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "You already have a payment awaiting approval ("
                            + pending.get("planCode") + "). Other plans unlock after it is approved or rejected.");
        }

        // Replace any previous open checkout for this user so owner doesn't see duplicates
        cancelOpenCheckouts(email);

        PlanInfo plan = resolvePlan(planCode, findUser(email));
        String ref = "upi_" + System.currentTimeMillis() + "_" + UUID.randomUUID().toString().substring(0, 6);

        PaymentRecord record = new PaymentRecord();
        record.setEmail(email.trim().toLowerCase(Locale.ROOT));
        record.setPlanCode(plan.code());
        record.setAmountPaise(plan.amountPaise());
        record.setCurrency("INR");
        record.setMethod("UPI");
        record.setPaymentRef(ref);
        record.setRazorpayOrderId(ref);
        record.setStatus("UPI_PENDING");
        paymentRecordRepository.save(record);

        // Remember chosen plan; Pro stays locked until owner approval
        User buyer = findUser(email);
        buyer.setPreferredPlan(plan.code());
        userRepository.save(buyer);

        String amountRupees = String.format(Locale.US, "%.2f", plan.amountPaise() / 100.0);
        String note = "InterviewAI " + plan.code() + " " + ref;
        String upiDeepLink = UriComponentsBuilder
                .fromUriString("upi://pay")
                .queryParam("pa", upiId)
                .queryParam("pn", payeeName)
                .queryParam("am", amountRupees)
                .queryParam("cu", "INR")
                .queryParam("tn", note)
                .build()
                .toUriString();

        String qrUrl = "https://api.qrserver.com/v1/create-qr-code/?size=240x240&data="
                + URLEncoder.encode(upiDeepLink, StandardCharsets.UTF_8);

        Map<String, Object> result = new HashMap<>();
        result.put("paymentRef", ref);
        result.put("planCode", plan.code());
        result.put("planName", plan.name());
        result.put("amountPaise", plan.amountPaise());
        result.put("amountRupees", amountRupees);
        result.put("displayAmount", plan.display());
        result.put("payeeName", payeeName);
        result.put("upiDeepLink", upiDeepLink);
        result.put("qrUrl", qrUrl);
        result.put("exactAmountNote", "Pay exactly " + plan.display() + " — not more, not less.");
        return result;
    }

    @Transactional
    public Map<String, Object> submitUtr(String email, String paymentRef, String utr) {
        if (utr == null || utr.trim().length() < 6) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Enter a valid UTR / Transaction ID from GPay (at least 6 characters).");
        }
        PaymentRecord record = paymentRecordRepository.findByPaymentRef(paymentRef)
                .or(() -> paymentRecordRepository.findByRazorpayOrderId(paymentRef))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Payment request not found"));

        if (!record.getEmail().equalsIgnoreCase(email)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This payment does not belong to you");
        }
        if ("PAID".equalsIgnoreCase(record.getStatus())) {
            return Map.of(
                    "success", true,
                    "status", "PAID",
                    "message", "Already approved. Features are unlocked."
            );
        }
        if ("REJECTED".equalsIgnoreCase(record.getStatus())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "This payment was rejected. Start a new payment.");
        }

        User buyer = findUser(email);
        String buyerName = buyer.getName() != null ? buyer.getName() : email;

        record.setUtr(utr.trim());
        record.setStatus("UPI_SUBMITTED");
        paymentRecordRepository.save(record);

        // Drop leftover pending checkouts so only this submission appears for the owner
        cancelOpenCheckouts(email, record.getPaymentRef());

        String amount = String.format(Locale.US, "₹%.0f", record.getAmountPaise() / 100.0);
        String approveApiUrl = publicBaseUrl.replaceAll("/$", "")
                + "/api/billing/upi/approve?ref=" + URLEncoder.encode(paymentRef, StandardCharsets.UTF_8)
                + "&secret=" + URLEncoder.encode(approveSecret, StandardCharsets.UTF_8);
        String approveAppUrl = frontendBaseUrl.replaceAll("/$", "") + "/payment-approvals";

        String ownerMsg = "InterviewAI payment to approve\n"
                + "Name: " + buyerName + "\n"
                + "User: " + email + "\n"
                + "Plan: " + record.getPlanCode() + "\n"
                + "Amount: " + amount + "\n"
                + "UTR: " + utr.trim() + "\n"
                + "Ref: " + paymentRef + "\n"
                + "Approve in app: " + approveAppUrl + "\n"
                + "Or quick link: " + approveApiUrl;

        boolean emailSent = notifyOwnerEmail(ownerMsg, amount, buyerName, email, record.getPlanCode(), paymentRef);

        Map<String, Object> result = new HashMap<>();
        result.put("success", true);
        result.put("status", "UPI_SUBMITTED");
        result.put("emailSent", emailSent);
        result.put("title", "Payment submitted for review");
        result.put("message",
                "Thanks! Your payment details were sent for review. You can leave this page — "
                        + "Pro features unlock only after the owner approves your payment.");
        result.put("reminder",
                "You do not need to stay on this page. We will unlock Pro after your payment is verified.");
        return result;
    }

    public Map<String, Object> pendingApprovalForUser(String email) {
        // Only UTR-submitted payments count as "pending approval" — open QR sessions must not block new checkout
        List<PaymentRecord> rows = paymentRecordRepository.findByEmailIgnoreCaseAndStatusInOrderByCreatedAtDesc(
                email.trim().toLowerCase(Locale.ROOT),
                List.of("UPI_SUBMITTED"));
        return rows.stream()
                .filter(r -> r.getUtr() != null && !r.getUtr().isBlank())
                .findFirst()
                .map(r -> {
                    Map<String, Object> m = new HashMap<>();
                    m.put("paymentRef", r.getPaymentRef() != null ? r.getPaymentRef() : r.getRazorpayOrderId());
                    m.put("planCode", r.getPlanCode());
                    m.put("status", r.getStatus());
                    m.put("displayAmount", String.format(Locale.US, "₹%.0f", r.getAmountPaise() / 100.0));
                    m.put("utr", r.getUtr());
                    m.put("createdAt", r.getCreatedAt());
                    return m;
                })
                .orElse(null);
    }

    public List<Map<String, Object>> listNewForOwner(String requesterEmail) {
        requireOwner(requesterEmail);
        // Only show submissions that need action (UTR received). Pending-without-UTR is checkout noise.
        return mapPayments(paymentRecordRepository.findByStatusInOrderByCreatedAtDesc(List.of("UPI_SUBMITTED"))
                .stream()
                .filter(r -> r.getUtr() != null && !r.getUtr().isBlank())
                .toList());
    }

    private void cancelOpenCheckouts(String email) {
        cancelOpenCheckouts(email, null);
    }

    private void cancelOpenCheckouts(String email, String keepRef) {
        String normalized = email.trim().toLowerCase(Locale.ROOT);
        List<PaymentRecord> open = paymentRecordRepository.findByEmailIgnoreCaseAndStatusInOrderByCreatedAtDesc(
                normalized, List.of("UPI_PENDING"));
        for (PaymentRecord r : open) {
            String ref = r.getPaymentRef() != null ? r.getPaymentRef() : r.getRazorpayOrderId();
            if (keepRef != null && keepRef.equals(ref)) continue;
            r.setStatus("CANCELLED");
            paymentRecordRepository.save(r);
        }
    }

    public List<Map<String, Object>> listHistoryForOwner(String requesterEmail) {
        requireOwner(requesterEmail);
        // Load broadly then filter — avoids brittle JPQL/status mismatches.
        // Only show real decisions (approved / rejected), not abandoned QR checkouts.
        return mapPayments(paymentRecordRepository.findAllByOrderByCreatedAtDesc().stream()
                .filter(r -> {
                    String s = r.getStatus() == null ? "" : r.getStatus().trim().toUpperCase(Locale.ROOT);
                    return "PAID".equals(s) || "REJECTED".equals(s) || "APPROVED".equals(s);
                })
                .toList());
    }

    public int countNewForOwner(String requesterEmail) {
        requireOwner(requesterEmail);
        return (int) paymentRecordRepository.findByStatusInOrderByCreatedAtDesc(List.of("UPI_SUBMITTED"))
                .stream()
                .filter(r -> r.getUtr() != null && !r.getUtr().isBlank())
                .count();
    }

    @Transactional
    public Map<String, Object> approveByOwner(String requesterEmail, String paymentRef) {
        requireOwner(requesterEmail);
        return unlockPayment(paymentRef);
    }

    @Transactional
    public Map<String, Object> rejectByOwner(String requesterEmail, String paymentRef) {
        requireOwner(requesterEmail);
        PaymentRecord record = findPayment(paymentRef);

        if ("PAID".equalsIgnoreCase(record.getStatus()) || "APPROVED".equalsIgnoreCase(record.getStatus())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Already approved — use History → Edit to change status");
        }
        if ("REJECTED".equalsIgnoreCase(record.getStatus())) {
            return Map.of("success", true, "message", "Already rejected");
        }
        record.setStatus("REJECTED");
        paymentRecordRepository.save(record);
        return Map.of(
                "success", true,
                "email", record.getEmail(),
                "message", "Rejected payment for " + record.getEmail()
        );
    }

    /**
     * Owner correction from History: flip PAID ↔ REJECTED after a mistaken decision.
     */
    @Transactional
    public Map<String, Object> correctStatusByOwner(String requesterEmail, String paymentRef, String newStatus) {
        requireOwner(requesterEmail);
        String target = newStatus == null ? "" : newStatus.trim().toUpperCase(Locale.ROOT);
        if ("APPROVED".equals(target)) target = "PAID";
        if (!"PAID".equals(target) && !"REJECTED".equals(target)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Status must be PAID or REJECTED");
        }

        PaymentRecord record = findPayment(paymentRef);
        String current = record.getStatus() == null ? "" : record.getStatus().trim().toUpperCase(Locale.ROOT);
        if ("APPROVED".equals(current)) current = "PAID";

        if (target.equals(current)) {
            return Map.of(
                    "success", true,
                    "status", current,
                    "email", record.getEmail(),
                    "message", "Status already " + ("PAID".equals(current) ? "Approved" : "Rejected")
            );
        }

        if ("PAID".equals(target)) {
            return forceUnlockPayment(record);
        }
        return forceRejectPayment(record);
    }

    /** Placeholder values shipped in config — never accept these as a real secret. */
    private static final Set<String> PLACEHOLDER_SECRETS =
            Set.of("interviewai-upi-approve", "change-me-in-render", "change-me");

    @Transactional
    public Map<String, Object> approve(String paymentRef, String secret) {
        if (approveSecret == null || approveSecret.isBlank()
                || PLACEHOLDER_SECRETS.contains(approveSecret.trim())) {
            log.error("PAYMENT_APPROVE_SECRET is not configured - refusing all approve links");
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Invalid approve secret");
        }
        if (secret == null || !MessageDigest.isEqual(
                secret.getBytes(StandardCharsets.UTF_8),
                approveSecret.getBytes(StandardCharsets.UTF_8))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Invalid approve secret");
        }
        return unlockPayment(paymentRef);
    }

    private PaymentRecord findPayment(String paymentRef) {
        return paymentRecordRepository.findByPaymentRef(paymentRef)
                .or(() -> paymentRecordRepository.findByRazorpayOrderId(paymentRef))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Payment not found"));
    }

    private List<Map<String, Object>> mapPayments(List<PaymentRecord> rows) {
        List<Map<String, Object>> out = new ArrayList<>();
        DateTimeFormatter fmt = DateTimeFormatter.ISO_LOCAL_DATE_TIME;
        for (PaymentRecord r : rows) {
            Map<String, Object> m = new HashMap<>();
            m.put("paymentRef", r.getPaymentRef() != null ? r.getPaymentRef() : r.getRazorpayOrderId());
            m.put("email", r.getEmail());
            m.put("userName", resolveUserName(r.getEmail()));
            m.put("planCode", r.getPlanCode());
            m.put("amountPaise", r.getAmountPaise());
            Integer paise = r.getAmountPaise();
            m.put("displayAmount", paise == null
                    ? "—"
                    : String.format(Locale.US, "₹%.0f", paise / 100.0));
            m.put("utr", r.getUtr());
            String status = r.getStatus() == null ? "" : r.getStatus().trim().toUpperCase(Locale.ROOT);
            if ("APPROVED".equals(status)) status = "PAID";
            m.put("status", status);
            m.put("createdAt", r.getCreatedAt() != null ? r.getCreatedAt().format(fmt) : null);
            out.add(m);
        }
        return out;
    }

    private String resolveUserName(String email) {
        return userRepository.findByEmail(email.trim().toLowerCase(Locale.ROOT))
                .or(() -> userRepository.findByEmail(email.trim()))
                .map(User::getName)
                .filter(n -> n != null && !n.isBlank())
                .orElse("—");
    }

    private Map<String, Object> unlockPayment(String paymentRef) {
        PaymentRecord record = findPayment(paymentRef);

        if ("PAID".equalsIgnoreCase(record.getStatus()) || "APPROVED".equalsIgnoreCase(record.getStatus())) {
            return Map.of(
                    "success", true,
                    "message", "Already approved for " + record.getEmail()
            );
        }
        if ("REJECTED".equalsIgnoreCase(record.getStatus())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Payment was rejected — use History → Edit to approve");
        }
        if (!"UPI_SUBMITTED".equalsIgnoreCase(record.getStatus())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Payment has no UTR yet — cannot approve");
        }
        return forceUnlockPayment(record);
    }

    private Map<String, Object> forceUnlockPayment(PaymentRecord record) {
        if (record.getUtr() == null || record.getUtr().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "UTR missing — cannot approve without a transaction ID");
        }

        User user = findUser(record.getEmail());
        applyPlan(user, record.getPlanCode());
        user.setPreferredPlan(record.getPlanCode());
        if (user.isReferralDiscountActive()) {
            user.setReferralDiscountActive(false);
        }
        userRepository.save(user);
        record.setStatus("PAID");
        paymentRecordRepository.save(record);
        planService.syncLedger(user);

        Map<String, Object> out = new HashMap<>();
        out.put("success", true);
        out.put("status", "PAID");
        out.put("email", record.getEmail());
        out.put("plan", record.getPlanCode());
        out.put("message", "Approved. Pro unlocked for " + record.getEmail());
        return out;
    }

    private Map<String, Object> forceRejectPayment(PaymentRecord record) {
        String previous = record.getStatus() == null ? "" : record.getStatus().trim().toUpperCase(Locale.ROOT);
        boolean wasPaid = "PAID".equals(previous) || "APPROVED".equals(previous);

        record.setStatus("REJECTED");
        paymentRecordRepository.save(record);

        if (wasPaid) {
            revokeBenefitsForPayment(record);
        }

        Map<String, Object> out = new HashMap<>();
        out.put("success", true);
        out.put("status", "REJECTED");
        out.put("email", record.getEmail());
        out.put("message", wasPaid
                ? "Changed to Rejected and revoked plan for " + record.getEmail()
                : "Rejected payment for " + record.getEmail());
        return out;
    }

    private void revokeBenefitsForPayment(PaymentRecord record) {
        User user = findUser(record.getEmail());
        if (planService.isOwner(user.getEmail())) {
            return;
        }

        String planCode = record.getPlanCode() == null ? "" : record.getPlanCode().trim().toUpperCase(Locale.ROOT);
        if (BillingService.PLAN_VIDEO_PACK.equals(planCode)) {
            int credits = Math.max(0, user.getVideoCredits() - 5);
            user.setVideoCredits(credits);
            userRepository.save(user);
            planService.syncLedger(user);
            return;
        }

        boolean otherPaidPro = paymentRecordRepository
                .findByEmailIgnoreCaseAndStatusInOrderByCreatedAtDesc(
                        record.getEmail().trim().toLowerCase(Locale.ROOT),
                        List.of("PAID", "APPROVED"))
                .stream()
                .anyMatch(r -> !Objects.equals(r.getId(), record.getId()) && isProPlanCode(r.getPlanCode()));

        if (!otherPaidPro) {
            planService.downgradeToFree(user);
            user.setPreferredPlan(null);
            userRepository.save(user);
            planService.syncLedger(user);
        }
    }

    private boolean isProPlanCode(String planCode) {
        if (planCode == null) return false;
        String c = planCode.trim().toUpperCase(Locale.ROOT);
        return BillingService.PLAN_PRO_MONTHLY.equals(c)
                || BillingService.PLAN_PRO_YEARLY.equals(c)
                || BillingService.PLAN_COMPANY_LIFETIME.equals(c);
    }

    private void requireOwner(String email) {
        if (!planService.isOwner(email)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Owner only");
        }
    }

    private boolean notifyOwnerEmail(String plainBody, String amount, String buyerName,
                                     String userEmail, String planCode, String ref) {
        try {
            String subject = "InterviewAI payment pending — " + amount + " — " + buyerName;
            String body = plainBody + "\n\nOpen Payment Approvals in the app to approve or reject.";
            emailDeliveryService.sendPlainText(ownerNotifyEmail, subject, body);
            return true;
        } catch (Exception e) {
            log.warn("Owner email notify failed: {}", e.getMessage());
            return false;
        }
    }

    private void applyPlan(User user, String planCode) {
        switch (planCode) {
            case BillingService.PLAN_PRO_MONTHLY -> planService.activatePro(user, 1);
            case BillingService.PLAN_PRO_YEARLY -> planService.activatePro(user, 12);
            case BillingService.PLAN_VIDEO_PACK -> planService.addVideoCredits(user, 5);
            case BillingService.PLAN_COMPANY_LIFETIME -> planService.activateLifetimePro(user);
            default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown plan");
        }
    }

    private User findUser(String email) {
        return userRepository.findByEmail(email.trim().toLowerCase(Locale.ROOT))
                .or(() -> userRepository.findByEmail(email.trim()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
    }

    private PlanInfo resolvePlan(String planCode, User user) {
        String code = planCode == null ? BillingService.PLAN_PRO_MONTHLY : planCode.trim().toUpperCase(Locale.ROOT);
        PlanInfo base = switch (code) {
            case BillingService.PLAN_PRO_MONTHLY -> new PlanInfo(code, "Career Pro Monthly", 69900, "₹699");
            case BillingService.PLAN_PRO_YEARLY -> new PlanInfo(code, "Career Pro Yearly", 499900, "₹4,999");
            case BillingService.PLAN_VIDEO_PACK -> new PlanInfo(code, "Video Interview Pack", 49900, "₹499");
            case BillingService.PLAN_COMPANY_LIFETIME -> new PlanInfo(code, "Company Pack Lifetime", BillingService.LIFETIME_AMOUNT_PAISE, BillingService.LIFETIME_DISPLAY);
            default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown plan: " + code);
        };
        if (user != null && user.isReferralDiscountActive()) {
            int discounted = (int) Math.round(base.amountPaise() * 0.85);
            // Razorpay/UPI amounts in paise; keep at least 100 paise (₹1)
            discounted = Math.max(100, discounted);
            String display = "₹" + String.format(Locale.US, "%,.0f", discounted / 100.0) + " (15% off)";
            return new PlanInfo(base.code(), base.name(), discounted, display);
        }
        return base;
    }

    private record PlanInfo(String code, String name, int amountPaise, String display) {}
}
