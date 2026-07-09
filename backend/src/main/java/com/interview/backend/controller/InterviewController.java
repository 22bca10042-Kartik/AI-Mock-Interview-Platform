package com.interview.backend.controller;

import com.interview.backend.dto.InterviewSummaryResponse;
import com.interview.backend.entity.Interview;
import com.interview.backend.repository.InterviewRepository;
import com.interview.backend.security.AuthHelper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api/interviews")
public class InterviewController {

    @Autowired
    private InterviewRepository interviewRepository;

    @Autowired
    private AuthHelper authHelper;

    @GetMapping
    public List<InterviewSummaryResponse> getMyInterviews() {
        String email = authHelper.requireEmail();
        return interviewRepository.findByEmailOrderByInterviewDateDesc(email).stream()
                .map(this::toSummary)
                .toList();
    }

    @GetMapping("/{id}")
    public Interview getInterview(@PathVariable Long id) {
        String email = authHelper.requireEmail();
        Interview interview = interviewRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Interview not found"));
        authHelper.requireOwner(interview.getEmail());
        return interview;
    }

    private InterviewSummaryResponse toSummary(Interview interview) {
        InterviewSummaryResponse summary = new InterviewSummaryResponse();
        summary.setId(interview.getId());
        summary.setRole(interview.getRole());
        summary.setCompany(interview.getCompany());
        summary.setInterviewType(normalizeType(interview.getInterviewType()));
        summary.setDurationMinutes(interview.getDurationMinutes());
        summary.setScore(interview.getScore());
        summary.setInterviewDate(interview.getInterviewDate());
        summary.setHasReport(interview.getReport() != null && !interview.getReport().isBlank());
        summary.setPreview(buildPreview(interview));
        return summary;
    }

    private String normalizeType(String type) {
        if (type == null || type.isBlank()) {
            return "TEXT_PRACTICE";
        }
        return type;
    }

    private String buildPreview(Interview interview) {
        if (interview.getReport() != null && !interview.getReport().isBlank()) {
            String line = interview.getReport().lines()
                    .filter(l -> !l.isBlank() && !l.startsWith("#"))
                    .findFirst()
                    .orElse("");
            return line.length() > 140 ? line.substring(0, 137) + "..." : line;
        }
        if (interview.getQuestions() != null && !interview.getQuestions().isBlank()) {
            String line = interview.getQuestions().lines().findFirst().orElse("");
            return line.length() > 140 ? line.substring(0, 137) + "..." : line;
        }
        return "Interview session";
    }
}
