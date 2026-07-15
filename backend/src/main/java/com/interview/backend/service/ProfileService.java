package com.interview.backend.service;

import com.interview.backend.dto.ChangePasswordRequest;
import com.interview.backend.dto.UpdateProfileRequest;
import com.interview.backend.dto.UserResponse;
import com.interview.backend.entity.User;
import com.interview.backend.repository.InterviewRepository;
import com.interview.backend.repository.OtpRepository;
import com.interview.backend.repository.PaymentRecordRepository;
import com.interview.backend.repository.ResumeRepository;
import com.interview.backend.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class ProfileService {

    private static final long MAX_PHOTO_SIZE = 5 * 1024 * 1024;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private InterviewRepository interviewRepository;

    @Autowired
    private ResumeRepository resumeRepository;

    @Autowired
    private OtpRepository otpRepository;

    @Autowired
    private PaymentRecordRepository paymentRecordRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private PlanService planService;

    @Value("${app.upload.dir:uploads}")
    private String uploadDir;

    public UserResponse getProfile(String email) {
        User user = findUserByEmail(email);
        planService.ensureReferralCode(user);
        UserResponse response = UserResponse.from(user);
        response.setPlanStatus(planService.statusFor(user));
        response.setOwner(planService.isOwner(user.getEmail()));
        return response;
    }

    public UserResponse updateProfile(String email, UpdateProfileRequest request) {
        User user = findUserByEmail(email);

        if (request.getName() != null) {
            user.setName(request.getName().trim());
        }
        if (request.getPhone() != null) {
            user.setPhone(request.getPhone().trim());
        }
        if (request.getBio() != null) {
            user.setBio(request.getBio().trim());
        }
        if (request.getJobTitle() != null) {
            user.setJobTitle(request.getJobTitle().trim());
        }
        if (request.getLocation() != null) {
            user.setLocation(request.getLocation().trim());
        }
        if (request.getLinkedinUrl() != null) {
            user.setLinkedinUrl(normalizeUrl(request.getLinkedinUrl().trim()));
        }
        if (request.getGithubUrl() != null) {
            user.setGithubUrl(normalizeUrl(request.getGithubUrl().trim()));
        }
        if (request.getPortfolioUrl() != null) {
            user.setPortfolioUrl(normalizeUrl(request.getPortfolioUrl().trim()));
        }
        if (request.getSkills() != null) {
            user.setSkills(serializeSkills(request.getSkills()));
        }

        userRepository.save(user);
        return UserResponse.from(user);
    }

    public UserResponse uploadPhoto(String email, MultipartFile file) throws IOException {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Please select an image to upload");
        }

        String contentType = file.getContentType();
        if (contentType == null || !contentType.startsWith("image/")) {
            throw new IllegalArgumentException("Only image files are allowed");
        }

        if (file.getSize() > MAX_PHOTO_SIZE) {
            throw new IllegalArgumentException("Image must be smaller than 5 MB");
        }

        User user = findUserByEmail(email);
        deletePhotoFile(user.getProfilePhotoUrl());

        String extension = getExtension(file.getOriginalFilename(), contentType);
        Path avatarDir = Paths.get(uploadDir, "avatars");
        Files.createDirectories(avatarDir);

        String filename = user.getId() + "-" + UUID.randomUUID() + extension;
        Path target = avatarDir.resolve(filename);
        Files.copy(file.getInputStream(), target);

        String photoUrl = "/uploads/avatars/" + filename;
        user.setProfilePhotoUrl(photoUrl);
        userRepository.save(user);

        return UserResponse.from(user);
    }

    public UserResponse removePhoto(String email) throws IOException {
        User user = findUserByEmail(email);
        deletePhotoFile(user.getProfilePhotoUrl());
        user.setProfilePhotoUrl(null);
        userRepository.save(user);
        return UserResponse.from(user);
    }

    public void changePassword(String email, ChangePasswordRequest request) {
        User user = findUserByEmail(email);

        if (!"LOCAL".equalsIgnoreCase(user.getAuthProvider())) {
            throw new IllegalStateException(
                    "Password cannot be changed for social login accounts");
        }

        if (user.getPassword() == null
                || !passwordEncoder.matches(
                        request.getCurrentPassword(), user.getPassword())) {
            throw new IllegalArgumentException("Current password is incorrect");
        }

        if (passwordEncoder.matches(request.getNewPassword(), user.getPassword())) {
            throw new IllegalArgumentException(
                    "New password must be different from current password");
        }

        user.setPassword(passwordEncoder.encode(request.getNewPassword()));
        userRepository.save(user);
    }

    @Transactional
    public void deleteAccount(String email, String password) {
        User user = findUserByEmail(email);

        if ("LOCAL".equalsIgnoreCase(user.getAuthProvider())) {
            if (password == null || password.isBlank()) {
                throw new IllegalArgumentException("Password is required to delete your account");
            }
            if (user.getPassword() == null || !passwordEncoder.matches(password, user.getPassword())) {
                throw new IllegalArgumentException("Incorrect password");
            }
        }

        try {
            deletePhotoFile(user.getProfilePhotoUrl());
        } catch (IOException ignored) {
            // continue deleting account data
        }

        // Keep usage ledger so re-registering with same email cannot reset free quotas.
        // Strip Pro from ledger — deleted users cannot reopen the same Pro without paying again.
        planService.syncLedger(user);
        planService.revokeProOnLedger(email);

        interviewRepository.deleteByEmail(email);
        resumeRepository.deleteByEmail(email);
        otpRepository.deleteByEmail(email);
        // Keep payment_records for audit; usage/plan restored from ledger.
        userRepository.delete(user);
    }

    private User findUserByEmail(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
    }

    private String serializeSkills(List<String> skills) {
        if (skills == null || skills.isEmpty()) {
            return null;
        }
        return skills.stream()
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .distinct()
                .collect(Collectors.joining(","));
    }

    private String normalizeUrl(String url) {
        if (url.isEmpty()) {
            return null;
        }
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            return "https://" + url;
        }
        return url;
    }

    private String getExtension(String originalFilename, String contentType) {
        if (originalFilename != null && originalFilename.contains(".")) {
            return originalFilename.substring(originalFilename.lastIndexOf('.'));
        }
        return switch (contentType) {
            case "image/png" -> ".png";
            case "image/gif" -> ".gif";
            case "image/webp" -> ".webp";
            default -> ".jpg";
        };
    }

    private void deletePhotoFile(String photoUrl) throws IOException {
        if (photoUrl == null || photoUrl.isBlank()) {
            return;
        }
        String filename = photoUrl.substring(photoUrl.lastIndexOf('/') + 1);
        Path path = Paths.get(uploadDir, "avatars", filename);
        Files.deleteIfExists(path);
    }
}
