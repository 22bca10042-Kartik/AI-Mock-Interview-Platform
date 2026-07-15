package com.interview.backend.security;

import com.interview.backend.repository.UserRepository;
import com.interview.backend.service.PlanService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Locale;

/**
 * Binds X-Device-Id on authenticated requests so free quotas stay shared
 * across accounts on the same browser even after login.
 */
@Component
public class DeviceBindingFilter extends OncePerRequestFilter {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PlanService planService;

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {

        String deviceId = request.getHeader("X-Device-Id");
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();

        if (deviceId != null && !deviceId.isBlank()
                && auth != null && auth.isAuthenticated()
                && auth.getPrincipal() instanceof String email
                && !email.isBlank()) {

            userRepository.findByEmail(email.trim().toLowerCase(Locale.ROOT))
                    .or(() -> userRepository.findByEmail(email.trim()))
                    .ifPresent(user -> {
                        if (user.getDeviceHash() == null || user.getDeviceHash().isBlank()) {
                            planService.bindDevice(user, deviceId, false);
                            userRepository.save(user);
                        }
                    });
        }

        filterChain.doFilter(request, response);
    }
}
