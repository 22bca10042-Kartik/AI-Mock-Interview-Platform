package com.interview.backend.controller;

import com.interview.backend.service.ResumeService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/resume")
public class ResumeController {

    @Autowired
    private ResumeService resumeService;

    @PostMapping("/upload")
    public String uploadResume(
            @RequestParam String email,
            @RequestParam MultipartFile file)
            throws Exception {

        resumeService.saveResume(email, file);

        return "Resume uploaded successfully.";
    }

    @GetMapping("/analyze")
    public String analyze(@RequestParam String email) {
        return resumeService.analyzeResume(email);
    }

    @GetMapping("/interview")
    public String interview(@RequestParam String email) {
        return resumeService.generateResumeQuestions(email);
    }
}
