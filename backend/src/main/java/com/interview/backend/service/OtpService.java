package com.interview.backend.service;

import com.interview.backend.dto.OtpResponse;
import com.interview.backend.entity.OtpVerification;
import com.interview.backend.repository.OtpRepository;
import com.interview.backend.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Random;

@Service
public class OtpService {

    private static final Logger log = LoggerFactory.getLogger(OtpService.class);
    private static final int OTP_EXPIRY_MINUTES = 10;
    private static final int RESEND_COOLDOWN_SECONDS = 60;

    @Autowired
    private OtpRepository otpRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private EmailDeliveryService emailDeliveryService;

    @Autowired
    private EmailDomainValidator emailDomainValidator;

    @Autowired
    private OtpRateLimiter otpRateLimiter;

    /** When true, OTP email config checks are relaxed for local testing. Rate limits still apply lightly. */
    @Value("${app.otp.dev-mode:false}")
    private boolean otpDevMode;

    public OtpResponse sendOtp(String email) {
        return sendOtp(email, null);
    }

    public OtpResponse sendOtp(String email, String clientIp) {
        String normalizedEmail = email.trim().toLowerCase();
        emailDomainValidator.requireLegitimateEmail(normalizedEmail);

        if (userRepository.findByEmail(normalizedEmail).isPresent()) {
            throw new IllegalArgumentException("Email already registered. Please login.");
        }

        enforceRateLimits(normalizedEmail, clientIp);
        String otp = createOtpRecord(normalizedEmail);
        OtpResponse response = sendEmail(
                normalizedEmail,
                otp,
                "Your InterviewAI verification code",
                "Your verification code is: " + otp
        );
        otpRateLimiter.recordSuccess(normalizedEmail, clientIp);
        return response;
    }

    /** OTP for forgot-password — email must already be registered. */
    public OtpResponse sendPasswordResetOtp(String email) {
        return sendPasswordResetOtp(email, null);
    }

    public OtpResponse sendPasswordResetOtp(String email, String clientIp) {
        String normalizedEmail = email.trim().toLowerCase();
        emailDomainValidator.requireLegitimateEmail(normalizedEmail);

        if (userRepository.findByEmail(normalizedEmail).isEmpty()) {
            throw new IllegalArgumentException("Email does not exist");
        }

        enforceRateLimits(normalizedEmail, clientIp);
        String otp = createOtpRecord(normalizedEmail);
        OtpResponse response = sendEmail(
                normalizedEmail,
                otp,
                "Your InterviewAI password reset code",
                "Your password reset code is: " + otp
        );
        otpRateLimiter.recordSuccess(normalizedEmail, clientIp);
        return response;
    }

    private void enforceRateLimits(String normalizedEmail, String clientIp) {
        if (!otpDevMode) {
            emailDeliveryService.validateConfiguration();
        }

        // Wait 60 seconds between OTPs for the same email
        otpRepository.findTopByEmailOrderByIdDesc(normalizedEmail).ifPresent(last -> {
            if (last.getCreatedAt() != null) {
                long secondsSinceLast =
                        java.time.Duration.between(last.getCreatedAt(), LocalDateTime.now()).getSeconds();
                if (secondsSinceLast < RESEND_COOLDOWN_SECONDS) {
                    throw new IllegalArgumentException(
                            "Please wait " + (RESEND_COOLDOWN_SECONDS - secondsSinceLast) +
                            " seconds before requesting another OTP."
                    );
                }
            }
        });

        // Cap spam: max 5 OTPs / email / hour, max 15 / IP / hour
        otpRateLimiter.checkEmail(normalizedEmail);
        otpRateLimiter.checkIp(clientIp);

        // Also count DB rows (survives short restarts better than memory alone)
        if (!otpDevMode) {
            long recentCount = otpRepository.countRecentByEmail(
                    normalizedEmail,
                    LocalDateTime.now().minusHours(1)
            );
            if (recentCount >= 5) {
                throw new IllegalArgumentException(
                        "Too many OTP requests. Please try again after an hour."
                );
            }
        }
    }

    private String createOtpRecord(String normalizedEmail) {
        String otp = String.format("%06d", new Random().nextInt(1_000_000));
        LocalDateTime now = LocalDateTime.now();

        OtpVerification record = new OtpVerification();
        record.setEmail(normalizedEmail);
        record.setOtp(otp);
        record.setCreatedAt(now);
        record.setExpiry(now.plusMinutes(OTP_EXPIRY_MINUTES));
        record.setUsed(false);
        otpRepository.save(record);
        return otp;
    }

    public boolean verifyOtp(String email, String otp) {
        String normalizedEmail = email.trim().toLowerCase();
        return otpRepository.findTopByEmailAndUsedFalseOrderByIdDesc(normalizedEmail)
                .map(record -> {
                    if (record.getExpiry().isBefore(LocalDateTime.now())) {
                        return false;
                    }
                    if (!record.getOtp().equals(otp.trim())) {
                        return false;
                    }
                    record.setUsed(true);
                    otpRepository.save(record);
                    return true;
                })
                .orElse(false);
    }

    private OtpResponse sendEmail(String email, String otp, String subject, String codeLine) {
        String body =
                "Hello,\n\n" +
                codeLine + "\n\n" +
                "This code expires in " + OTP_EXPIRY_MINUTES + " minutes.\n\n" +
                "If you did not request this, you can ignore this email.\n\n" +
                "— InterviewAI";

        try {
            emailDeliveryService.validateConfiguration();
            emailDeliveryService.sendPlainText(email, subject, body);
            return new OtpResponse(
                    "OTP sent. Check your inbox — if you don't see it within two minutes, "
                            + "open Spam/Promotions and mark the message as Not spam so future codes arrive in Inbox."
            );
        } catch (Exception e) {
            log.warn("OTP email failed for {}: {}", email, e.getMessage());
            throw new IllegalStateException(
                    "OTP could not be sent. Please try again in a moment."
            );
        }
    }
}
