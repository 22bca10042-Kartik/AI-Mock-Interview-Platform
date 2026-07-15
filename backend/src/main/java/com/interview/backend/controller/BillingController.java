package com.interview.backend.controller;

import com.interview.backend.entity.User;
import com.interview.backend.repository.UserRepository;
import com.interview.backend.security.AuthHelper;
import com.interview.backend.service.BillingService;
import com.interview.backend.service.PlanService;
import com.interview.backend.service.UpiBillingService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Locale;
import java.util.Map;

@RestController
@RequestMapping("/api/billing")
public class BillingController {

    @Autowired
    private BillingService billingService;

    @Autowired
    private UpiBillingService upiBillingService;

    @Autowired
    private PlanService planService;

    @Autowired
    private AuthHelper authHelper;

    @Autowired
    private UserRepository userRepository;

    @GetMapping("/plans")
    public ResponseEntity<?> plans() {
        return ResponseEntity.ok(Map.of(
                "plans", billingService.listPlans(),
                "razorpayReady", billingService.razorpayConfigured(),
                "upi", upiBillingService.upiConfig(),
                "freeLimits", Map.of(
                        "textInterviewsPerMonth", PlanService.FREE_TEXT_LIMIT,
                        "codingSessionsPerMonth", PlanService.FREE_CODING_LIMIT,
                        "resumeScansPerMonth", PlanService.FREE_RESUME_LIMIT,
                        "videoInterviewsPerMonth", PlanService.FREE_VIDEO_LIMIT,
                        "textMaxQuestions", PlanService.FREE_TEXT_MAX_QUESTIONS,
                        "codingMaxQuestions", PlanService.FREE_CODING_MAX_QUESTIONS,
                        "topTierProOnly", true
                )
        ));
    }

    @GetMapping("/status")
    public ResponseEntity<?> status() {
        String email = authHelper.requireEmail();
        User user = userRepository.findByEmail(email.toLowerCase(Locale.ROOT))
                .or(() -> userRepository.findByEmail(email))
                .orElseThrow();
        Map<String, Object> status = new java.util.HashMap<>(planService.statusFor(user));
        Map<String, Object> pending = upiBillingService.pendingApprovalForUser(email);
        if (pending != null) {
            status.put("pendingPayment", pending);
        }
        status.put("activePlanCode", user.getPreferredPlan());
        return ResponseEntity.ok(status);
    }

    @PostMapping("/create-order")
    public ResponseEntity<?> createOrder(@RequestBody Map<String, String> body) {
        String email = authHelper.requireEmail();
        String planCode = body.getOrDefault("planCode", BillingService.PLAN_PRO_MONTHLY);
        return ResponseEntity.ok(billingService.createOrder(email, planCode));
    }

    @PostMapping("/verify")
    public ResponseEntity<?> verify(@RequestBody Map<String, String> body) {
        String email = authHelper.requireEmail();
        return ResponseEntity.ok(billingService.verifyPayment(
                email,
                body.get("razorpay_order_id"),
                body.get("razorpay_payment_id"),
                body.get("razorpay_signature")
        ));
    }

    @PostMapping("/upi/start")
    public ResponseEntity<?> startUpi(@RequestBody Map<String, String> body) {
        String email = authHelper.requireEmail();
        String planCode = body.getOrDefault("planCode", BillingService.PLAN_PRO_MONTHLY);
        return ResponseEntity.ok(upiBillingService.startUpiPayment(email, planCode));
    }

    @PostMapping("/upi/submit-utr")
    public ResponseEntity<?> submitUtr(@RequestBody Map<String, String> body) {
        String email = authHelper.requireEmail();
        return ResponseEntity.ok(upiBillingService.submitUtr(
                email,
                body.get("paymentRef"),
                body.get("utr")
        ));
    }

    @GetMapping("/upi/pending")
    public ResponseEntity<?> pending() {
        String email = authHelper.requireEmail();
        return ResponseEntity.ok(Map.of(
                "payments", upiBillingService.listNewForOwner(email),
                "newCount", upiBillingService.countNewForOwner(email)
        ));
    }

    @GetMapping("/upi/history")
    public ResponseEntity<?> history() {
        String email = authHelper.requireEmail();
        return ResponseEntity.ok(Map.of("payments", upiBillingService.listHistoryForOwner(email)));
    }

    @GetMapping("/upi/new-count")
    public ResponseEntity<?> newCount() {
        String email = authHelper.requireEmail();
        return ResponseEntity.ok(Map.of("count", upiBillingService.countNewForOwner(email)));
    }

    @PostMapping("/upi/approve-owner")
    public ResponseEntity<?> approveOwner(@RequestBody Map<String, String> body) {
        String email = authHelper.requireEmail();
        return ResponseEntity.ok(upiBillingService.approveByOwner(email, body.get("paymentRef")));
    }

    @PostMapping("/upi/reject-owner")
    public ResponseEntity<?> rejectOwner(@RequestBody Map<String, String> body) {
        String email = authHelper.requireEmail();
        return ResponseEntity.ok(upiBillingService.rejectByOwner(email, body.get("paymentRef")));
    }

    /** Owner correction from History: change PAID ↔ REJECTED after a mistake. */
    @PostMapping("/upi/correct-status")
    public ResponseEntity<?> correctStatus(@RequestBody Map<String, String> body) {
        String email = authHelper.requireEmail();
        return ResponseEntity.ok(upiBillingService.correctStatusByOwner(
                email,
                body.get("paymentRef"),
                body.get("status")
        ));
    }

    /** Owner opens this link from email/WhatsApp to unlock the buyer's plan. */
    @GetMapping(value = "/upi/approve", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> approveUpi(
            @RequestParam("ref") String ref,
            @RequestParam("secret") String secret) {
        try {
            Map<String, Object> result = upiBillingService.approve(ref, secret);
            String msg = String.valueOf(result.get("message"));
            return ResponseEntity.ok("""
                    <!DOCTYPE html><html><head><meta charset="utf-8"><title>Approved</title>
                    <style>body{font-family:system-ui;max-width:480px;margin:3rem auto;padding:1rem}
                    .ok{background:#ecfdf5;border:1px solid #6ee7b7;padding:1rem;border-radius:12px}</style>
                    </head><body><div class="ok"><h1>Payment approved</h1><p>%s</p>
                    <p>User can refresh the app to use Pro features.</p></div></body></html>
                    """.formatted(escape(msg)));
        } catch (Exception e) {
            return ResponseEntity.status(400).body("""
                    <!DOCTYPE html><html><head><meta charset="utf-8"><title>Failed</title>
                    <style>body{font-family:system-ui;max-width:480px;margin:3rem auto;padding:1rem}
                    .err{background:#fef2f2;border:1px solid #fecaca;padding:1rem;border-radius:12px}</style>
                    </head><body><div class="err"><h1>Could not approve</h1><p>%s</p></div></body></html>
                    """.formatted(escape(e.getMessage() != null ? e.getMessage() : "Error")));
        }
    }

    private static String escape(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
