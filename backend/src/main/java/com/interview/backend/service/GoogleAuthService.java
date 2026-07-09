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

    public GoogleAuthResult authenticate(String idToken) throws Exception {
        String url = "https://oauth2.googleapis.com/tokeninfo?id_token=" + idToken;
        String response = restTemplate.getForObject(url, String.class);

        ObjectMapper mapper = new ObjectMapper();
        JsonNode node = mapper.readTree(response);

        if (node.has("error")) {
            throw new IllegalArgumentException("Invalid Google token");
        }

        String email = node.get("email").asText();
        String name = node.has("name") ? node.get("name").asText() : email.split("@")[0];
        String googleId = node.get("sub").asText();

        User user = userRepository.findByEmail(email).orElse(null);

        if (user == null) {
            user = new User();
            user.setName(name);
            user.setEmail(email);
            user.setGoogleId(googleId);
            user.setAuthProvider("GOOGLE");
            user.setRole("STUDENT");
            user.setPassword(null);
            userRepository.save(user);
        } else if (user.getGoogleId() == null) {
            user.setGoogleId(googleId);
            user.setAuthProvider("GOOGLE");
            userRepository.save(user);
        }

        return new GoogleAuthResult(
                jwtUtil.generateToken(user.getEmail()),
                user.getEmail()
        );
    }

    public record GoogleAuthResult(String token, String email) {}
}
