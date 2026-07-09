package com.interview.backend.controller;

import com.interview.backend.dto.LoginRequest;
import com.interview.backend.dto.LoginResponse;
import com.interview.backend.dto.OtpResponse;
import com.interview.backend.dto.SendOtpRequest;
import com.interview.backend.dto.UserRequest;
import com.interview.backend.dto.UserResponse;
import com.interview.backend.entity.User;
import com.interview.backend.repository.UserRepository;
import com.interview.backend.security.JwtUtil;
import com.interview.backend.service.OtpService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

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

    @PostMapping("/send-otp")
    public ResponseEntity<OtpResponse> sendOtp(
            @Valid @RequestBody SendOtpRequest request) {
        try {
            OtpResponse response = otpService.sendOtp(request.getEmail());
            return ResponseEntity.ok(response);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return ResponseEntity.badRequest().body(new OtpResponse(e.getMessage()));
        }
    }

    @PostMapping("/register")
    public ResponseEntity<String> register(
            @Valid @RequestBody UserRequest request) {

        if (userRepository.findByEmail(request.getEmail()).isPresent()) {
            return ResponseEntity.badRequest().body("User already exists");
        }

        if (!otpService.verifyOtp(request.getEmail(), request.getOtp())) {
            return ResponseEntity.badRequest().body("Invalid or expired OTP");
        }

        User user = new User();
        user.setName(request.getName());
        user.setEmail(request.getEmail());
        user.setRole(request.getRole());
        user.setAuthProvider("LOCAL");
        user.setPassword(passwordEncoder.encode(request.getPassword()));

        userRepository.save(user);

        return ResponseEntity.ok("User Registered Successfully");
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@Valid @RequestBody LoginRequest request) {
        User user = userRepository
                .findByEmail(request.getEmail())
                .orElse(null);

        if (user == null) {
            return ResponseEntity.badRequest()
                    .body(Map.of("message", "User not found"));
        }

        if (user.getPassword() == null) {
            return ResponseEntity.badRequest()
                    .body(Map.of("message", "Invalid Password"));
        }

        if (!passwordEncoder.matches(request.getPassword(), user.getPassword())) {
            return ResponseEntity.badRequest()
                    .body(Map.of("message", "Invalid Password"));
        }

        String token = jwtUtil.generateToken(user.getEmail());
        return ResponseEntity.ok(
                new LoginResponse(token, UserResponse.from(user)));
    }
}
