package com.interview.backend.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.interview.backend.entity.PaymentRecord;
import com.interview.backend.entity.User;
import com.interview.backend.repository.PaymentRecordRepository;
import com.interview.backend.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.server.ResponseStatusException;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.*;

@Service
public class BillingService {

    public static final String PLAN_PRO_MONTHLY = "PRO_MONTHLY";
    public static final String PLAN_PRO_YEARLY = "PRO_YEARLY";
    public static final String PLAN_VIDEO_PACK = "VIDEO_PACK_5";
    public static final String PLAN_COMPANY_LIFETIME = "COMPANY_PACK_LIFETIME";
    public static final int LIFETIME_AMOUNT_PAISE = 1499900;
    public static final String LIFETIME_DISPLAY = "₹14,999";

    @Value("${razorpay.key.id:}")
    private String razorpayKeyId;

    @Value("${razorpay.key.secret:}")
    private String razorpayKeySecret;

    @Autowired
    private RestTemplate restTemplate;

    @Autowired
    private PaymentRecordRepository paymentRecordRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PlanService planService;

    private final ObjectMapper objectMapper = new ObjectMapper();

    public List<Map<String, Object>> listPlans() {
        List<Map<String, Object>> plans = new ArrayList<>();
        plans.add(plan(PLAN_PRO_MONTHLY, "Career Pro — Monthly", 69900,
                "Unlimited text, live video, coding, and resume AI for 30 days", "₹699",
                List.of("Unlimited text practice", "Unlimited live video", "Coding + resume AI", "Priority AI coaching", "Full interview history")));
        plans.add(plan(PLAN_PRO_YEARLY, "Career Pro — Yearly", 499900,
                "Full Career Pro for 12 months — best for campus placement season", "₹4,999",
                List.of("Everything in Monthly", "12 months full access", "Best value vs monthly", "Placement-season ready", "Priority AI coaching")));
        plans.add(plan(PLAN_VIDEO_PACK, "Video Interview Pack", 49900,
                "5 proctor-style live video sessions — add-on when you only need video practice", "₹499",
                List.of("5 live video interviews", "Proctor-style feedback", "Works on Free Starter", "Credits never expire")));
        // Lifetime Career Pro
        plans.add(plan(PLAN_COMPANY_LIFETIME, "Company Pack — Lifetime", LIFETIME_AMOUNT_PAISE,
                "One-time lifetime access: full Career Pro forever", LIFETIME_DISPLAY,
                List.of("Lifetime Career Pro", "Unlimited interviews forever", "Coding + resume AI forever", "Live video included", "No renewals — pay once")));
        return plans;
    }

    public boolean razorpayConfigured() {
        return razorpayKeyId != null && !razorpayKeyId.isBlank()
                && razorpayKeySecret != null && !razorpayKeySecret.isBlank();
    }

    @Transactional
    public Map<String, Object> createOrder(String email, String planCode) {
        PlanDef def = resolve(planCode);
        User user = findUser(email);

        if (planService.isOwner(email)) {
            planService.activatePro(user, 120);
            return Map.of(
                    "alreadyPro", true,
                    "message", "Owner account — Pro is free forever. No payment needed."
            );
        }

        if (!razorpayConfigured()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Payments are not configured yet. Set RAZORPAY_KEY_ID and RAZORPAY_KEY_SECRET on the server.");
        }

        Map<String, Object> body = new HashMap<>();
        body.put("amount", def.amountPaise());
        body.put("currency", "INR");
        body.put("receipt", "rcpt_" + System.currentTimeMillis());
        body.put("notes", Map.of("email", email, "plan", planCode));

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBasicAuth(razorpayKeyId, razorpayKeySecret);

        ResponseEntity<String> response = restTemplate.exchange(
                "https://api.razorpay.com/v1/orders",
                HttpMethod.POST,
                new HttpEntity<>(body, headers),
                String.class
        );

        try {
            JsonNode json = objectMapper.readTree(response.getBody());
            String orderId = json.get("id").asText();

            PaymentRecord record = new PaymentRecord();
            record.setEmail(email);
            record.setPlanCode(planCode);
            record.setAmountPaise(def.amountPaise());
            record.setRazorpayOrderId(orderId);
            record.setStatus("CREATED");
            paymentRecordRepository.save(record);

            Map<String, Object> result = new HashMap<>();
            result.put("orderId", orderId);
            result.put("amount", def.amountPaise());
            result.put("currency", "INR");
            result.put("keyId", razorpayKeyId);
            result.put("planCode", planCode);
            result.put("planName", def.name());
            result.put("displayAmount", def.display());
            return result;
        } catch (Exception e) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Could not create Razorpay order");
        }
    }

    @Transactional
    public Map<String, Object> verifyPayment(String email, String orderId, String paymentId, String signature) {
        PaymentRecord record = paymentRecordRepository.findByRazorpayOrderId(orderId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown order"));

        if (!record.getEmail().equalsIgnoreCase(email)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Order does not belong to this user");
        }

        if (!razorpayConfigured()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Payments not configured");
        }

        String payload = orderId + "|" + paymentId;
        if (!hmacSha256(payload, razorpayKeySecret).equals(signature)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid payment signature");
        }

        if ("PAID".equalsIgnoreCase(record.getStatus())) {
            User paidUser = findUser(email);
            return Map.of(
                    "success", true,
                    "plan", paidUser.getPlan(),
                    "planExpiresAt", paidUser.getPlanExpiresAt(),
                    "videoCredits", paidUser.getVideoCredits(),
                    "message", "Payment already verified. Features are unlocked."
            );
        }

        User user = findUser(email);
        applyPlan(user, record.getPlanCode());

        record.setRazorpayPaymentId(paymentId);
        record.setStatus("PAID");
        paymentRecordRepository.save(record);

        return Map.of(
                "success", true,
                "plan", user.getPlan(),
                "planExpiresAt", user.getPlanExpiresAt(),
                "videoCredits", user.getVideoCredits(),
                "message", "Payment successful. Advanced features unlocked."
        );
    }

    private void applyPlan(User user, String planCode) {
        switch (planCode) {
            case PLAN_PRO_MONTHLY -> planService.activatePro(user, 1);
            case PLAN_PRO_YEARLY -> planService.activatePro(user, 12);
            case PLAN_VIDEO_PACK -> planService.addVideoCredits(user, 5);
            case PLAN_COMPANY_LIFETIME -> planService.activateLifetimePro(user);
            default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown plan");
        }
    }

    private User findUser(String email) {
        return userRepository.findByEmail(email.trim().toLowerCase(Locale.ROOT))
                .or(() -> userRepository.findByEmail(email.trim()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
    }

    private PlanDef resolve(String planCode) {
        return switch (planCode) {
            case PLAN_PRO_MONTHLY -> new PlanDef(PLAN_PRO_MONTHLY, "Career Pro Monthly", 69900, "₹699");
            case PLAN_PRO_YEARLY -> new PlanDef(PLAN_PRO_YEARLY, "Career Pro Yearly", 499900, "₹4,999");
            case PLAN_VIDEO_PACK -> new PlanDef(PLAN_VIDEO_PACK, "Video Interview Pack", 49900, "₹499");
            case PLAN_COMPANY_LIFETIME -> new PlanDef(PLAN_COMPANY_LIFETIME, "Company Pack Lifetime", LIFETIME_AMOUNT_PAISE, LIFETIME_DISPLAY);
            default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown plan: " + planCode);
        };
    }

    private Map<String, Object> plan(String code, String name, int paise, String desc, String display, List<String> features) {
        Map<String, Object> m = new HashMap<>();
        m.put("code", code);
        m.put("name", name);
        m.put("amountPaise", paise);
        m.put("displayAmount", display);
        m.put("description", desc);
        m.put("features", features);
        m.put("lifetime", PLAN_COMPANY_LIFETIME.equals(code));
        return m;
    }

    private String hmacSha256(String data, String secret) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] hash = mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : hash) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Signature error");
        }
    }

    private record PlanDef(String code, String name, int amountPaise, String display) {}
}
