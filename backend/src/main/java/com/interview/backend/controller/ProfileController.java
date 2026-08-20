package com.interview.backend.controller;

import com.interview.backend.dto.ChangePasswordRequest;
import com.interview.backend.dto.UpdateProfileRequest;
import com.interview.backend.dto.UserResponse;
import com.interview.backend.entity.ProfilePhoto;
import com.interview.backend.service.ProfileService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.Duration;
import java.util.Map;

@RestController
@RequestMapping("/api/profile")
public class ProfileController {

    @Autowired
    private ProfileService profileService;

    @GetMapping("/me")
    public ResponseEntity<UserResponse> getProfile(Authentication authentication) {
        return ResponseEntity.ok(
                profileService.getProfile(authentication.getName()));
    }

    @PutMapping
    public ResponseEntity<UserResponse> updateProfile(
            Authentication authentication,
            @Valid @RequestBody UpdateProfileRequest request) {
        return ResponseEntity.ok(
                profileService.updateProfile(authentication.getName(), request));
    }

    /**
     * Avatars are public so they render in the navbar without an auth header.
     * Only the resized JPEG is exposed — no filename, owner email, or metadata.
     */
    @GetMapping("/photo/{userId}")
    public ResponseEntity<byte[]> getPhoto(@PathVariable Long userId) {
        return profileService.findPhoto(userId)
                .map(this::photoResponse)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    private ResponseEntity<byte[]> photoResponse(ProfilePhoto photo) {
        MediaType type = photo.getContentType() == null
                ? MediaType.IMAGE_JPEG
                : MediaType.parseMediaType(photo.getContentType());
        return ResponseEntity.ok()
                .contentType(type)
                .cacheControl(CacheControl.maxAge(Duration.ofDays(7)).cachePublic())
                .body(photo.getData());
    }

    @PostMapping("/photo")
    public ResponseEntity<?> uploadPhoto(
            Authentication authentication,
            @RequestParam("file") MultipartFile file) {
        try {
            return ResponseEntity.ok(
                    profileService.uploadPhoto(authentication.getName(), file));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        } catch (IOException e) {
            return ResponseEntity.internalServerError()
                    .body(Map.of("message", "Failed to upload photo"));
        }
    }

    @DeleteMapping("/photo")
    public ResponseEntity<?> removePhoto(Authentication authentication) {
        try {
            return ResponseEntity.ok(
                    profileService.removePhoto(authentication.getName()));
        } catch (IOException e) {
            return ResponseEntity.internalServerError()
                    .body(Map.of("message", "Failed to remove photo"));
        }
    }

    @PutMapping("/password")
    public ResponseEntity<?> changePassword(
            Authentication authentication,
            @Valid @RequestBody ChangePasswordRequest request) {
        try {
            profileService.changePassword(authentication.getName(), request);
            return ResponseEntity.ok(Map.of("message", "Password updated successfully"));
        } catch (IllegalArgumentException | IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @DeleteMapping
    public ResponseEntity<?> deleteAccount(
            Authentication authentication,
            @RequestBody(required = false) Map<String, String> body) {
        try {
            String password = body != null ? body.get("password") : null;
            profileService.deleteAccount(authentication.getName(), password);
            return ResponseEntity.ok(Map.of("message", "Account deleted successfully"));
        } catch (IllegalArgumentException | IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }
}
