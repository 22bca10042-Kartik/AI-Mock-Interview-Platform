package com.interview.backend.service;

import com.interview.backend.entity.DeviceQuotaLedger;
import com.interview.backend.entity.User;
import com.interview.backend.repository.DeviceQuotaLedgerRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.Locale;

@Service
public class DeviceQuotaService {

    private static final int FREE_TEXT_LIMIT = 2;
    private static final int FREE_CODING_LIMIT = 1;
    private static final int FREE_RESUME_LIMIT = 1;

    @Value("${app.device.secret:${jwt.secret:interviewai-device-salt}}")
    private String deviceSecret;

    @Value("${app.owner.email:}")
    private String ownerEmail;

    @Autowired
    private DeviceQuotaLedgerRepository deviceQuotaLedgerRepository;

    public String hashDeviceId(String rawDeviceId) {
        if (rawDeviceId == null) return null;
        String trimmed = rawDeviceId.trim();
        if (trimmed.length() < 8 || trimmed.length() > 128) return null;
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(deviceSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] digest = mac.doFinal(trimmed.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * On register/login: link device to user and apply the device's free usage
     * so a second email on the same browser cannot get a fresh free tier.
     */
    @Transactional
    public void bindAndMerge(User user, String rawDeviceId, boolean newRegistration) {
        if (user == null || isOwner(user.getEmail())) return;
        String hash = hashDeviceId(rawDeviceId);
        if (hash == null) return;

        user.setDeviceHash(hash);
        DeviceQuotaLedger device = deviceQuotaLedgerRepository.findByDeviceHash(hash)
                .orElseGet(() -> {
                    DeviceQuotaLedger ledger = new DeviceQuotaLedger();
                    ledger.setDeviceHash(hash);
                    ledger.setUsagePeriodStart(LocalDateTime.now());
                    return ledger;
                });

        resetPeriodIfExpired(device);
        resetPeriodIfExpired(user);

        alignUsagePeriod(user, device);

        // Second+ free signup on same device — no fresh free tier
        boolean duplicateDeviceSignup = newRegistration && device.getAccountsRegistered() >= 1;

        mergeMaxUsageIntoUser(user, device);

        if (duplicateDeviceSignup) {
            exhaustFreeTier(user, device);
        }

        if (newRegistration) {
            device.setAccountsRegistered(device.getAccountsRegistered() + 1);
        }

        pushUserUsageToDevice(user, device);
        deviceQuotaLedgerRepository.save(device);
    }

    /** Keep device ledger in sync whenever user usage changes. */
    @Transactional
    public void syncFromUser(User user) {
        if (user == null || user.getDeviceHash() == null || user.getDeviceHash().isBlank()) return;
        if (isOwner(user.getEmail())) return;

        DeviceQuotaLedger device = deviceQuotaLedgerRepository.findByDeviceHash(user.getDeviceHash())
                .orElseGet(() -> {
                    DeviceQuotaLedger ledger = new DeviceQuotaLedger();
                    ledger.setDeviceHash(user.getDeviceHash());
                    ledger.setUsagePeriodStart(user.getUsagePeriodStart() != null
                            ? user.getUsagePeriodStart()
                            : LocalDateTime.now());
                    return ledger;
                });

        resetPeriodIfExpired(device);
        resetPeriodIfExpired(user);
        alignUsagePeriod(user, device);
        pushUserUsageToDevice(user, device);
        deviceQuotaLedgerRepository.save(device);
    }

    public boolean deviceAlreadyUsedFreeTier(String rawDeviceId) {
        String hash = hashDeviceId(rawDeviceId);
        if (hash == null) return false;
        return deviceQuotaLedgerRepository.findByDeviceHash(hash)
                .map(device -> {
                    resetPeriodIfExpired(device);
                    return device.getAccountsRegistered() >= 1
                            || device.getTextInterviewsUsed() > 0
                            || device.getCodingSessionsUsed() > 0
                            || device.getResumeScansUsed() > 0;
                })
                .orElse(false);
    }

    private void exhaustFreeTier(User user, DeviceQuotaLedger device) {
        user.setTextInterviewsUsed(Math.max(user.getTextInterviewsUsed(), FREE_TEXT_LIMIT));
        user.setCodingSessionsUsed(Math.max(user.getCodingSessionsUsed(), FREE_CODING_LIMIT));
        user.setResumeScansUsed(Math.max(user.getResumeScansUsed(), FREE_RESUME_LIMIT));
        pushUserUsageToDevice(user, device);
    }

    private void pushUserUsageToDevice(User user, DeviceQuotaLedger device) {
        device.setTextInterviewsUsed(Math.max(device.getTextInterviewsUsed(), user.getTextInterviewsUsed()));
        device.setCodingSessionsUsed(Math.max(device.getCodingSessionsUsed(), user.getCodingSessionsUsed()));
        device.setResumeScansUsed(Math.max(device.getResumeScansUsed(), user.getResumeScansUsed()));
        device.setVideoInterviewsUsed(Math.max(device.getVideoInterviewsUsed(), user.getVideoInterviewsUsed()));
        if (device.getUsagePeriodStart() == null) {
            device.setUsagePeriodStart(user.getUsagePeriodStart());
        }
    }

    private void mergeMaxUsageIntoUser(User user, DeviceQuotaLedger device) {
        user.setTextInterviewsUsed(Math.max(user.getTextInterviewsUsed(), device.getTextInterviewsUsed()));
        user.setCodingSessionsUsed(Math.max(user.getCodingSessionsUsed(), device.getCodingSessionsUsed()));
        user.setResumeScansUsed(Math.max(user.getResumeScansUsed(), device.getResumeScansUsed()));
        user.setVideoInterviewsUsed(Math.max(user.getVideoInterviewsUsed(), device.getVideoInterviewsUsed()));
    }

    private void alignUsagePeriod(User user, DeviceQuotaLedger device) {
        LocalDateTime userStart = user.getUsagePeriodStart();
        LocalDateTime deviceStart = device.getUsagePeriodStart();
        LocalDateTime aligned;
        if (userStart == null && deviceStart == null) {
            aligned = LocalDateTime.now();
        } else if (userStart == null) {
            aligned = deviceStart;
        } else if (deviceStart == null) {
            aligned = userStart;
        } else {
            aligned = userStart.isBefore(deviceStart) ? userStart : deviceStart;
        }
        user.setUsagePeriodStart(aligned);
        device.setUsagePeriodStart(aligned);
    }

    private void resetPeriodIfExpired(User user) {
        LocalDateTime start = user.getUsagePeriodStart();
        if (start == null || start.plusMonths(1).isBefore(LocalDateTime.now())) {
            user.setUsagePeriodStart(LocalDateTime.now());
            user.setTextInterviewsUsed(0);
            user.setCodingSessionsUsed(0);
            user.setResumeScansUsed(0);
            user.setVideoInterviewsUsed(0);
        }
    }

    private void resetPeriodIfExpired(DeviceQuotaLedger device) {
        LocalDateTime start = device.getUsagePeriodStart();
        if (start == null || start.plusMonths(1).isBefore(LocalDateTime.now())) {
            device.setUsagePeriodStart(LocalDateTime.now());
            device.setTextInterviewsUsed(0);
            device.setCodingSessionsUsed(0);
            device.setResumeScansUsed(0);
            device.setVideoInterviewsUsed(0);
        }
    }

    private boolean isOwner(String email) {
        if (email == null || ownerEmail == null || ownerEmail.isBlank()) return false;
        return email.trim().equalsIgnoreCase(ownerEmail.trim());
    }
}
