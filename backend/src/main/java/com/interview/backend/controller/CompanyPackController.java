package com.interview.backend.controller;

import com.interview.backend.plan.PlanFeature;
import com.interview.backend.security.AuthHelper;
import com.interview.backend.service.AIService;
import com.interview.backend.service.PlanService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * Pro-only: company-style interview question packs (Amazon, Google, TCS, etc.).
 */
@RestController
@RequestMapping("/api/company-pack")
public class CompanyPackController {

    @Autowired
    private AuthHelper authHelper;

    @Autowired
    private PlanService planService;

    @Autowired
    private AIService aiService;

    @PostMapping("/generate")
    public Map<String, String> generate(@RequestBody Map<String, String> body) {
        String email = authHelper.requireEmail();
        planService.requireAndConsume(email, PlanFeature.COMPANY_PACK);

        String company = body.getOrDefault("company", "Google");
        String role = body.getOrDefault("role", "Software Engineer");
        String difficulty = body.getOrDefault("difficulty", "Medium");

        String questions = aiService.generateQuestions(
                company,
                role,
                difficulty,
                8
        );

        return Map.of(
                "company", company,
                "role", role,
                "questions", questions
        );
    }
}
