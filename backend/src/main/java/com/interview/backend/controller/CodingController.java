package com.interview.backend.controller;

import com.interview.backend.dto.CodingRequest;
import com.interview.backend.plan.PlanFeature;
import com.interview.backend.security.AuthHelper;
import com.interview.backend.service.CodingService;
import com.interview.backend.service.InterviewHistoryService;
import com.interview.backend.service.JudgeService;
import com.interview.backend.service.PlanService;
import com.interview.backend.util.InterviewInputValidator;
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

    @Autowired
    private PlanService planService;

    @Autowired
    private JudgeService judgeService;

    @PostMapping("/generate")
    public String generateQuestions(@RequestBody CodingRequest request) {
        String email = authHelper.requireEmail();
        var user = planService.requireAndConsume(email, PlanFeature.CODING_SESSION);
        String company = request.getCompany() != null && !request.getCompany().isBlank()
                ? request.getCompany().trim()
                : "Tech Company";
        InterviewInputValidator.requireLabelText(company, "Company");
        InterviewInputValidator.requireLabelText(request.getTopic(), "Topic");
        planService.assertCompanyAllowed(user, company);
        int requested = request.getQuestionCount() != null ? request.getQuestionCount() : 3;
        int count = planService.clampQuestionCount(
                user, requested, PlanService.FREE_CODING_MAX_QUESTIONS);
        return codingService.generateQuestions(
                company,
                request.getTopic().trim(),
                request.getDifficulty() != null ? request.getDifficulty() : "Medium",
                count,
                email
        );
    }

    /** Run Code: sample test cases only, shown in full. */
    @PostMapping("/run")
    public JudgeService.JudgeResult run(@RequestBody CodingRequest request) {
        String email = authHelper.requireEmail();
        return judgeService.run(
                request.getProblemId(),
                email,
                request.getCode(),
                request.getLanguage()
        );
    }

    /** Submit: every test case, including hidden ones, which stay hidden in the reply. */
    @PostMapping("/submit")
    public JudgeService.JudgeResult submit(@RequestBody CodingRequest request) {
        String email = authHelper.requireEmail();
        return judgeService.submit(
                request.getProblemId(),
                email,
                request.getCode(),
                request.getLanguage()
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
