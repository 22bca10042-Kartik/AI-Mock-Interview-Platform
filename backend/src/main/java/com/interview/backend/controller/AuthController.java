package com.interview.backend.controller;

import com.interview.backend.dto.LoginRequest;
import com.interview.backend.dto.LoginResponse;
import com.interview.backend.dto.OtpResponse;
import com.interview.backend.dto.ResetPasswordRequest;
import com.interview.backend.dto.SendOtpRequest;
import com.interview.backend.dto.UserRequest;
import com.interview.backend.dto.UserResponse;
import com.interview.backend.entity.User;
import com.interview.backend.repository.UserRepository;
import com.interview.backend.security.JwtUtil;
import com.interview.backend.service.OtpService;
import com.interview.backend.service.PlanService;
import com.interview.backend.service.EmailDomainValidator;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import jakarta.servlet.http.HttpServletRequest;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/auth")
public class AuthController {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private OtpService otpService;

    @Autowired
    private JwtUtil jwtUtil;

    @Autowired
    private PlanService planService;

    @Autowired
    private EmailDomainValidator emailDomainValidator;

    @GetMapping("/check-username")
    public ResponseEntity<?> checkUsername(@RequestParam String username) {
        try {
            EmailDomainValidator.requireUsername(username);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.ok(Map.of("available", false, "message", e.getMessage()));
        }
        String normalized = username.trim().toLowerCase(Locale.ROOT);
        boolean taken = userRepository.existsByUsernameIgnoreCase(normalized);
        if (taken) {
            return ResponseEntity.ok(Map.of("available", false, "message", "Username already exists"));
        }
        return ResponseEntity.ok(Map.of("available", true));
    }

    @GetMapping("/check-referral")
    public ResponseEntity<?> checkReferral(@RequestParam(required = false) String code) {
        return verifyReferral(code);
    }

    @PostMapping("/check-referral")
    public ResponseEntity<?> checkReferralPost(@RequestBody(required = false) Map<String, String> body) {
        String code = body == null ? null : body.get("code");
        return verifyReferral(code);
    }

    private ResponseEntity<?> verifyReferral(String code) {
        if (code == null || code.isBlank()) {
            return ResponseEntity.ok(Map.of("valid", false, "message", "Enter a referral code"));
        }
        String normalized = code.trim().toUpperCase(Locale.ROOT);
        return userRepository.findByReferralCodeIgnoreCase(normalized)
                .<ResponseEntity<?>>map(referrer -> ResponseEntity.ok(Map.of(
                        "valid", true,
                        "discountPercent", 15,
                        "message", "Referral code applied — 15% off all plans"
                )))
                .orElseGet(() -> ResponseEntity.ok(Map.of(
                        "valid", false,
                        "message", "Invalid referral code"
                )));
    }

    @PostMapping("/send-otp")
    public ResponseEntity<OtpResponse> sendOtp(
            @Valid @RequestBody SendOtpRequest request,
            HttpServletRequest httpRequest) {
        try {
            OtpResponse response = otpService.sendOtp(request.getEmail(), clientIp(httpRequest));
            return ResponseEntity.ok(response);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return ResponseEntity.badRequest().body(new OtpResponse(e.getMessage()));
        }
    }

    @PostMapping("/register")
    public ResponseEntity<?> register(
            @Valid @RequestBody UserRequest request) {

        try {
            emailDomainValidator.requireLegitimateEmail(request.getEmail());
            EmailDomainValidator.requireUsername(request.getUsername());
            EmailDomainValidator.requirePhone(request.getPhone());
            EmailDomainValidator.requireStrongPassword(request.getPassword());
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }

        String email = request.getEmail().trim().toLowerCase(Locale.ROOT);
        String username = request.getUsername().trim().toLowerCase(Locale.ROOT);

        if (userRepository.findByEmail(email).isPresent()) {
            return ResponseEntity.badRequest().body("User already exists");
        }
        if (userRepository.existsByUsernameIgnoreCase(username)) {
            return ResponseEntity.badRequest().body("Username already exists");
        }

        if (!otpService.verifyOtp(email, request.getOtp())) {
            return ResponseEntity.badRequest().body("Invalid or expired OTP");
        }

        User user = new User();
        user.setName(request.getName().trim());
        user.setUsername(username);
        user.setEmail(email);
        user.setPhone(request.getPhone().trim());
        user.setRole(request.getRole());
        user.setAuthProvider("LOCAL");
        user.setPassword(passwordEncoder.encode(request.getPassword()));
        user.setUsagePeriodStart(LocalDateTime.now());
        user.setReferralCode(generateUniqueReferralCode());

        String referred = request.getReferralCode() == null ? "" : request.getReferralCode().trim().toUpperCase(Locale.ROOT);
        if (!referred.isBlank()) {
            var referrerOpt = userRepository.findByReferralCodeIgnoreCase(referred);
            if (referrerOpt.isEmpty()) {
                return ResponseEntity.badRequest().body("Invalid referral code");
            }
            User referrer = referrerOpt.get();
            if (referrer.getEmail().equalsIgnoreCase(email)) {
                return ResponseEntity.badRequest().body("You cannot use your own referral code");
            }
            user.setReferredByCode(referrer.getReferralCode());
            user.setReferralDiscountActive(true);
        }

        String selected = request.getSelectedPlan() == null ? "FREE" : request.getSelectedPlan().trim().toUpperCase(Locale.ROOT);
        if (!List.of("FREE", "PRO_MONTHLY", "PRO_YEARLY", "COMPANY_PACK_LIFETIME").contains(selected)) {
            selected = "FREE";
        }
        user.setPreferredPlan(selected);

        if (planService.isOwner(email)) {
            user.setPlan("PRO");
            user.setPlanExpiresAt(null);
            user.setPreferredPlan("PRO_MONTHLY");
            user.setReferralDiscountActive(false);
        } else {
            user.setPlan("FREE");
            planService.restoreFromLedger(user);
        }

        planService.bindDevice(user, request.getDeviceId(), true);

        userRepository.save(user);
        planService.syncLedger(user);

        boolean deviceFreeUsed = planService.deviceFreeTierAlreadyUsed(request.getDeviceId());

        if (planService.isOwner(email)) {
            return ResponseEntity.ok(Map.of(
                    "message", "Owner account created with free Career Pro access",
                    "referralCode", user.getReferralCode()
            ));
        }
        if (!"FREE".equals(selected)) {
                        return ResponseEntity.ok(Map.of(
                    "message", "Your account is created. Complete UPI payment to finish setup. Pro unlocks after owner approval.",
                    "referralCode", user.getReferralCode(),
                    "selectedPlan", selected,
                    "referralDiscount", user.isReferralDiscountActive(),
                    "deviceFreeUsed", deviceFreeUsed
            ));
        }
        return ResponseEntity.ok(Map.of(
                "message", deviceFreeUsed
                        ? "Your account is created. This device already used its free allowance — sign in to continue on Free limits."
                        : "Your account is created. Please sign in to continue.",
                "referralCode", user.getReferralCode(),
                "deviceFreeUsed", deviceFreeUsed
        ));
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@Valid @RequestBody LoginRequest request) {
        String loginId = request.getEmail() == null ? "" : request.getEmail().trim();
        User user = null;
        if (loginId.contains("@")) {
            user = userRepository.findByEmail(loginId.toLowerCase(Locale.ROOT)).orElse(null);
        } else {
            user = userRepository.findByUsernameIgnoreCase(loginId).orElse(null);
        }

        if (user == null) {
            return ResponseEntity.badRequest()
                    .body(Map.of("message", loginId.contains("@")
                            ? "Email does not exist"
                            : "Username does not exist"));
        }

        if (user.getPassword() == null) {
            return ResponseEntity.badRequest()
                    .body(Map.of("message", "Invalid Password"));
        }

        if (!passwordEncoder.matches(request.getPassword(), user.getPassword())) {
            return ResponseEntity.badRequest()
                    .body(Map.of("message", "Invalid Password"));
        }

        if (planService.isOwner(user.getEmail())) {
            user.setPlan("PRO");
            user.setPlanExpiresAt(null);
            userRepository.save(user);
        }

        planService.ensureReferralCode(user);
        planService.bindDevice(user, request.getDeviceId(), false);
        planService.syncLedger(user);
        userRepository.save(user);

        String token = jwtUtil.generateToken(user.getEmail());
        UserResponse response = UserResponse.from(user);
        Map<String, Object> status = planService.statusFor(user);
        response.setPlanStatus(status);
        response.setOwner(planService.isOwner(user.getEmail()));
        response.setPaymentSetupRequired(planService.needsPaymentSetup(user));
        return ResponseEntity.ok(new LoginResponse(token, response));
    }

    @PostMapping("/forgot-password/send-otp")
    public ResponseEntity<OtpResponse> sendForgotPasswordOtp(
            @Valid @RequestBody SendOtpRequest request,
            HttpServletRequest httpRequest) {
        try {
            return ResponseEntity.ok(otpService.sendPasswordResetOtp(request.getEmail(), clientIp(httpRequest)));
        } catch (IllegalArgumentException | IllegalStateException e) {
            return ResponseEntity.badRequest().body(new OtpResponse(e.getMessage()));
        }
    }

    @PostMapping("/forgot-password/reset")
    public ResponseEntity<?> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        try {
            EmailDomainValidator.requireStrongPassword(request.getNewPassword());
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }

        String email = request.getEmail().trim().toLowerCase(Locale.ROOT);
        User user = userRepository.findByEmail(email).orElse(null);
        if (user == null) {
            return ResponseEntity.badRequest().body(Map.of("message", "Email does not exist"));
        }

        if (!otpService.verifyOtp(email, request.getOtp())) {
            return ResponseEntity.badRequest().body(Map.of("message", "Invalid or expired OTP"));
        }

        user.setPassword(passwordEncoder.encode(request.getNewPassword()));
        if (user.getAuthProvider() == null || "GOOGLE".equalsIgnoreCase(user.getAuthProvider())) {
            // Allow email/password login after resetting password on Google accounts
            if (user.getAuthProvider() == null) {
                user.setAuthProvider("LOCAL");
            }
        }
        userRepository.save(user);

        return ResponseEntity.ok(Map.of("message", "Password updated. Please sign in with your new password."));
    }

    private String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        String realIp = request.getHeader("X-Real-IP");
        if (realIp != null && !realIp.isBlank()) {
            return realIp.trim();
        }
        return request.getRemoteAddr() == null ? "unknown" : request.getRemoteAddr();
    }

    private String generateUniqueReferralCode() {
        for (int i = 0; i < 12; i++) {
            String code = UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase(Locale.ROOT);
            if (userRepository.findByReferralCodeIgnoreCase(code).isEmpty()) {
                return code;
            }
        }
        return UUID.randomUUID().toString().replace("-", "").substring(0, 10).toUpperCase(Locale.ROOT);
    }
}
