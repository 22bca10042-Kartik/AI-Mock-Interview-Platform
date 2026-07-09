package com.interview.backend.service;

import com.interview.backend.dto.OtpResponse;
import com.interview.backend.entity.OtpVerification;
import com.interview.backend.repository.OtpRepository;
import com.interview.backend.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.Random;

@Service
public class OtpService {

    private static final Logger log = LoggerFactory.getLogger(OtpService.class);
    private static final int OTP_EXPIRY_MINUTES = 10;
    private static final int RESEND_COOLDOWN_SECONDS = 60;
    private static final int MAX_OTP_PER_HOUR = 5;

    @Autowired
    private OtpRepository otpRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JavaMailSender mailSender;

    @Value("${spring.mail.username:}")
    private String mailUsername;

    @Value("${spring.mail.password:}")
    private String mailPassword;

    private String trimmedMailUsername() {
        return mailUsername == null ? "" : mailUsername.trim();
    }

    private String trimmedMailPassword() {
        return mailPassword == null ? "" : mailPassword.trim();
    }

    public OtpResponse sendOtp(String email) {
        String normalizedEmail = email.trim().toLowerCase();

        if (userRepository.findByEmail(normalizedEmail).isPresent()) {
            throw new IllegalArgumentException("Email already registered. Please login.");
        }

        validateMailConfig();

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

        long recentCount = otpRepository.countRecentByEmail(
                normalizedEmail,
                LocalDateTime.now().minusHours(1)
        );
        if (recentCount >= MAX_OTP_PER_HOUR) {
            throw new IllegalArgumentException(
                    "Too many OTP requests. Please try again after an hour."
            );
        }

        String otp = String.format("%06d", new Random().nextInt(1_000_000));
        LocalDateTime now = LocalDateTime.now();

        OtpVerification record = new OtpVerification();
        record.setEmail(normalizedEmail);
        record.setOtp(otp);
        record.setCreatedAt(now);
        record.setExpiry(now.plusMinutes(OTP_EXPIRY_MINUTES));
        record.setUsed(false);
        otpRepository.save(record);

        sendEmail(normalizedEmail, otp);

        return new OtpResponse("OTP sent to your email. Please check your inbox (and spam folder).");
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

    private void validateMailConfig() {
        String username = trimmedMailUsername();
        String password = trimmedMailPassword();

        if (!StringUtils.hasText(username)) {
            throw new IllegalStateException(
                    "Email service is not configured. Set spring.mail.username in application-local.properties."
            );
        }
        if (!StringUtils.hasText(password) ||
                password.contains("REPLACE") ||
                password.contains("your-gmail")) {
            throw new IllegalStateException(
                    "Gmail App Password is not set. Update spring.mail.password in application-local.properties."
            );
        }
    }

    private void sendEmail(String email, String otp) {
        try {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(trimmedMailUsername());
            message.setTo(email);
            message.setSubject("InterviewAI - Email Verification OTP");
            message.setText(
                    "Hello,\n\n" +
                    "Your InterviewAI verification code is: " + otp + "\n\n" +
                    "This code expires in " + OTP_EXPIRY_MINUTES + " minutes.\n\n" +
                    "If you did not request this, please ignore this email.\n\n" +
                    "— InterviewAI Team"
            );
            mailSender.send(message);
            log.info("OTP email sent to {}", email);
        } catch (Exception e) {
            log.error("Failed to send OTP email to {}", email, e);
            String detail = extractMailError(e);
            throw new IllegalStateException(
                    "Failed to send OTP email. " + detail
            );
        }
    }

    private String extractMailError(Exception e) {
        Throwable cause = e;
        while (cause != null) {
            String msg = cause.getMessage();
            if (msg != null) {
                if (msg.contains("Application-specific password required")) {
                    return "Gmail requires an App Password (not your regular password). "
                            + "Enable 2-Step Verification, then create one at "
                            + "https://myaccount.google.com/apppasswords";
                }
                if (msg.contains("Authentication failed") || msg.contains("535")) {
                    return "Gmail rejected the login. Regenerate your App Password in "
                            + "application-local.properties and restart the backend.";
                }
            }
            cause = cause.getCause();
        }
        return "Check your Gmail App Password in application-local.properties.";
    }
}
