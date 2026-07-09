package com.interview.backend.service;

import com.interview.backend.dto.OtpResponse;
import com.interview.backend.entity.OtpVerification;
import com.interview.backend.repository.OtpRepository;
import com.interview.backend.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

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
    private EmailDeliveryService emailDeliveryService;

    public OtpResponse sendOtp(String email) {
        String normalizedEmail = email.trim().toLowerCase();

        if (userRepository.findByEmail(normalizedEmail).isPresent()) {
            throw new IllegalArgumentException("Email already registered. Please login.");
        }

        emailDeliveryService.validateConfiguration();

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

    private void sendEmail(String email, String otp) {
        emailDeliveryService.sendPlainText(
                email,
                "InterviewAI - Email Verification OTP",
                "Hello,\n\n" +
                "Your InterviewAI verification code is: " + otp + "\n\n" +
                "This code expires in " + OTP_EXPIRY_MINUTES + " minutes.\n\n" +
                "If you did not request this, please ignore this email.\n\n" +
                "— InterviewAI Team"
        );
    }
}
