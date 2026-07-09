package com.interview.backend.controller;

import com.interview.backend.dto.CodingRequest;
import com.interview.backend.security.AuthHelper;
import com.interview.backend.service.CodingService;
import com.interview.backend.service.InterviewHistoryService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/coding")
public class CodingController {

    @Autowired
    private CodingService codingService;

    @Autowired
    private InterviewHistoryService interviewHistoryService;

    @Autowired
    private AuthHelper authHelper;

    @PostMapping("/generate")
    public String generateQuestions(@RequestBody CodingRequest request) {
        authHelper.requireEmail();
        int count = request.getQuestionCount() != null ? request.getQuestionCount() : 3;
        return codingService.generateQuestions(
                request.getCompany() != null ? request.getCompany() : "Tech Company",
                request.getTopic(),
                request.getDifficulty() != null ? request.getDifficulty() : "Medium",
                count
        );
    }

    @PostMapping("/run-tests")
    public String runTests(@RequestBody CodingRequest request) {
        authHelper.requireEmail();
        return codingService.runTestCases(
                request.getProblem(),
                request.getCode(),
                request.getLanguage() != null ? request.getLanguage() : "javascript",
                request.getTestCases()
        );
    }

    @PostMapping("/evaluate-session")
    public String evaluateSession(@RequestBody CodingRequest request) {
        String email = authHelper.requireEmail();
        if (request.getEmail() != null && !request.getEmail().equalsIgnoreCase(email)) {
            authHelper.requireOwner(request.getEmail());
        }

        String report = codingService.evaluateSession(
                request.getCompany(),
                request.getTopic(),
                request.getDifficulty(),
                request.getQuestions(),
                request.getCodes(),
                request.getAllTestResults()
        );

        interviewHistoryService.saveCodingSession(
                email,
                request.getCompany(),
                request.getTopic(),
                request.getDifficulty(),
                request.getQuestions(),
                request.getCodes(),
                request.getAllTestResults(),
                report
        );

        return report;
    }
}
