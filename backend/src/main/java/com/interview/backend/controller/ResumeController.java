package com.interview.backend.controller;

import com.interview.backend.service.ResumeService;
import com.interview.backend.plan.PlanFeature;
import com.interview.backend.security.AuthHelper;
import com.interview.backend.service.PlanService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/resume")
public class ResumeController {

    @Autowired
    private ResumeService resumeService;

    @Autowired
    private AuthHelper authHelper;

    @Autowired
    private PlanService planService;

    @PostMapping("/upload")
    public String uploadResume(
            @RequestParam String email,
            @RequestParam MultipartFile file)
            throws Exception {
        String current = authHelper.requireEmail();
        authHelper.requireOwner(email);
        resumeService.saveResume(current, file);
        return "Resume uploaded successfully.";
    }

    @GetMapping("/analyze")
    public String analyze(@RequestParam String email) {
        String current = authHelper.requireEmail();
        authHelper.requireOwner(email);
        planService.requireAndConsume(current, PlanFeature.RESUME_ANALYZE);
        return resumeService.analyzeResume(current);
    }

    @GetMapping("/interview")
    public String interview(@RequestParam String email) {
        String current = authHelper.requireEmail();
        authHelper.requireOwner(email);
        planService.requireAndConsume(current, PlanFeature.RESUME_QUESTIONS);
        return resumeService.generateResumeQuestions(current);
    }
}
