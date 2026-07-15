package com.interview.backend.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.interview.backend.entity.User;
import com.interview.backend.repository.UserRepository;
import com.interview.backend.security.JwtUtil;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

@Service
public class GoogleAuthService {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RestTemplate restTemplate;

    @Autowired
    private JwtUtil jwtUtil;

    @Autowired
    private EmailDomainValidator emailDomainValidator;

    @Autowired
    private PlanService planService;

    public GoogleAuthResult authenticate(String idToken) throws Exception {
        String url = "https://oauth2.googleapis.com/tokeninfo?id_token=" + idToken;
        String response = restTemplate.getForObject(url, String.class);

        ObjectMapper mapper = new ObjectMapper();
        JsonNode node = mapper.readTree(response);

        if (node.has("error")) {
            throw new IllegalArgumentException("Invalid Google token");
        }

        String email = node.get("email").asText();
        emailDomainValidator.requireLegitimateEmail(email);
        String name = node.has("name") ? node.get("name").asText() : email.split("@")[0];
        String googleId = node.get("sub").asText();
        String normalizedEmail = email.trim().toLowerCase();

        User user = userRepository.findByEmail(normalizedEmail)
                .or(() -> userRepository.findByEmail(email))
                .orElse(null);

        if (user == null) {
            user = new User();
            user.setName(name);
            user.setEmail(normalizedEmail);
            user.setGoogleId(googleId);
            user.setAuthProvider("GOOGLE");
            user.setRole("STUDENT");
            user.setPassword(null);
            user.setPlan("FREE");
            user.setUsagePeriodStart(java.time.LocalDateTime.now());
            user.setUsername(allocateUsername(normalizedEmail));
            user.setReferralCode(allocateReferralCode());
            planService.restoreFromLedger(user);
            userRepository.save(user);
            planService.syncLedger(user);
        } else if (user.getGoogleId() == null) {
            user.setGoogleId(googleId);
            user.setAuthProvider("GOOGLE");
            if (user.getUsername() == null || user.getUsername().isBlank()) {
                user.setUsername(allocateUsername(normalizedEmail));
            }
            if (user.getReferralCode() == null || user.getReferralCode().isBlank()) {
                user.setReferralCode(allocateReferralCode());
            }
            userRepository.save(user);
        }

        return new GoogleAuthResult(
                jwtUtil.generateToken(user.getEmail()),
                user.getEmail()
        );
    }

    private String allocateUsername(String email) {
        String base = email.split("@")[0].toLowerCase().replaceAll("[^a-z0-9._]", "");
        if (base.length() < 3) base = "user" + base;
        if (base.length() > 18) base = base.substring(0, 18);
        String candidate = base;
        int i = 0;
        while (userRepository.existsByUsernameIgnoreCase(candidate)) {
            i++;
            candidate = base + i;
            if (candidate.length() > 24) candidate = base.substring(0, 16) + i;
        }
        return candidate;
    }

    private String allocateReferralCode() {
        for (int i = 0; i < 12; i++) {
            String code = java.util.UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase();
            if (userRepository.findByReferralCodeIgnoreCase(code).isEmpty()) {
                return code;
            }
        }
        return java.util.UUID.randomUUID().toString().replace("-", "").substring(0, 10).toUpperCase();
    }

    public record GoogleAuthResult(String token, String email) {}
}
