package com.interview.backend.service;

import com.interview.backend.dto.ChangePasswordRequest;
import com.interview.backend.dto.UpdateProfileRequest;
import com.interview.backend.dto.UserResponse;
import com.interview.backend.entity.ProfilePhoto;
import com.interview.backend.entity.User;
import com.interview.backend.repository.InterviewRepository;
import com.interview.backend.repository.OtpRepository;
import com.interview.backend.repository.PaymentRecordRepository;
import com.interview.backend.repository.ProfilePhotoRepository;
import com.interview.backend.repository.ResumeRepository;
import com.interview.backend.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
public class ProfileService {

    private static final long MAX_PHOTO_SIZE = 5 * 1024 * 1024;

    /** Avatars are downscaled before storage so a free-tier database stays small. */
    private static final int MAX_AVATAR_PX = 512;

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

    @Autowired
    private ProfilePhotoRepository profilePhotoRepository;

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

        byte[] resized = downscaleToJpeg(file.getBytes());

        ProfilePhoto photo = profilePhotoRepository.findByUserId(user.getId())
                .orElseGet(ProfilePhoto::new);
        photo.setUserId(user.getId());
        photo.setContentType("image/jpeg");
        photo.setData(resized);
        photo.setUpdatedAt(java.time.LocalDateTime.now());
        profilePhotoRepository.save(photo);

        // Cache-busting suffix so the browser drops the previous avatar.
        user.setProfilePhotoUrl("/api/profile/photo/" + user.getId()
                + "?v=" + photo.getUpdatedAt().toString().hashCode());
        userRepository.save(user);

        return UserResponse.from(user);
    }

    @Transactional(readOnly = true)
    public Optional<ProfilePhoto> findPhoto(Long userId) {
        return profilePhotoRepository.findByUserId(userId);
    }

    @Transactional
    public UserResponse removePhoto(String email) throws IOException {
        User user = findUserByEmail(email);
        profilePhotoRepository.deleteByUserId(user.getId());
        user.setProfilePhotoUrl(null);
        userRepository.save(user);
        return UserResponse.from(user);
    }

    /**
     * Re-encodes any uploaded image as a bounded JPEG. Also strips EXIF metadata,
     * which commonly carries GPS coordinates from phone cameras.
     */
    private byte[] downscaleToJpeg(byte[] original) throws IOException {
        BufferedImage source = ImageIO.read(new ByteArrayInputStream(original));
        if (source == null) {
            throw new IllegalArgumentException("That file is not a readable image");
        }

        int width = source.getWidth();
        int height = source.getHeight();
        double scale = Math.min(1.0, (double) MAX_AVATAR_PX / Math.max(width, height));
        int targetW = Math.max(1, (int) Math.round(width * scale));
        int targetH = Math.max(1, (int) Math.round(height * scale));

        BufferedImage target = new BufferedImage(targetW, targetH, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = target.createGraphics();
        try {
            // Transparent PNGs would otherwise turn black once flattened to JPEG.
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, targetW, targetH);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                    RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(source, 0, 0, targetW, targetH, null);
        } finally {
            g.dispose();
        }

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        if (!ImageIO.write(target, "jpg", out)) {
            throw new IOException("Could not encode the image");
        }
        return out.toByteArray();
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

        profilePhotoRepository.deleteByUserId(user.getId());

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

}
