package com.interview.backend.controller;



import com.interview.backend.dto.ConversationMessage;

import com.interview.backend.dto.InterviewEvaluationRequest;

import com.interview.backend.dto.LiveInterviewEvaluateRequest;

import com.interview.backend.dto.LiveInterviewResponse;

import com.interview.backend.dto.LiveInterviewStartRequest;

import com.interview.backend.dto.LiveInterviewTurnRequest;

import com.interview.backend.dto.RoleRequest;
import com.interview.backend.dto.TranscribeRequest;

import com.interview.backend.dto.VideoInterviewEvaluationRequest;

import com.interview.backend.dto.VideoInterviewRequest;

import com.interview.backend.entity.Interview;

import com.interview.backend.repository.InterviewRepository;

import com.interview.backend.service.AIService;
import com.interview.backend.service.InterviewHistoryService;
import com.interview.backend.security.AuthHelper;

import org.springframework.beans.factory.annotation.Autowired;

import org.springframework.web.bind.annotation.*;



import java.time.LocalDateTime;

import java.util.stream.Collectors;



@RestController

@RequestMapping("/api/ai")

public class AIController {



    @Autowired

    private AIService aiService;



    @Autowired
    private InterviewRepository interviewRepository;

    @Autowired
    private InterviewHistoryService interviewHistoryService;

    @Autowired
    private AuthHelper authHelper;



    @PostMapping("/generate")

    public String generateQuestions(@RequestBody RoleRequest request) {
        String email = authHelper.requireEmail();
        if (request.getEmail() != null && !request.getEmail().equalsIgnoreCase(email)) {
            authHelper.requireOwner(request.getEmail());
        }

        String questions = aiService.generateQuestions(
                request.getRole(),
                request.getDifficulty(),
                request.getQuestionCount()
        );

        interviewHistoryService.startTextPractice(email, request.getRole(), questions);

        return questions;
    }



    @PostMapping("/evaluate")

    public String evaluateInterview(@RequestBody InterviewEvaluationRequest request) {
        String email = authHelper.requireEmail();
        if (request.getEmail() != null && !request.getEmail().equalsIgnoreCase(email)) {
            authHelper.requireOwner(request.getEmail());
        }

        String report = aiService.evaluateAnswers(
                request.getRole(),
                request.getQuestions(),
                request.getAnswers()
        );

        interviewHistoryService.completeTextPractice(
                email,
                request.getQuestions(),
                request.getAnswers(),
                report
        );

        return report;
    }



    @PostMapping("/live/start")

    public LiveInterviewResponse startLiveInterview(
            @RequestBody LiveInterviewStartRequest request) {
        String email = authHelper.requireEmail();
        if (request.getEmail() != null && !request.getEmail().equalsIgnoreCase(email)) {
            authHelper.requireOwner(request.getEmail());
        }

        LiveInterviewResponse response = aiService.startLiveInterview(
                request.getCompany(),
                request.getRole(),
                request.getDifficulty(),
                request.getDurationMinutes()
        );

        interviewHistoryService.startLiveVideo(
                email,
                request.getCompany(),
                request.getRole(),
                request.getDurationMinutes(),
                response.getMessage()
        );

        return response;
    }



    @PostMapping("/live/turn")
    public LiveInterviewResponse liveInterviewTurn(
            @RequestBody LiveInterviewTurnRequest request) {
        authHelper.requireEmail();
        return aiService.processLiveTurn(
                request.getCompany(),
                request.getRole(),
                request.getDifficulty(),
                request.getDurationMinutes(),
                request.getTimeRemainingSeconds(),
                request.getCandidateAnswer(),
                request.getConversation()
        );
    }

    @PostMapping("/transcribe")
    public String transcribeAudio(@RequestBody TranscribeRequest request) {
        authHelper.requireEmail();
        return aiService.transcribeAudio(request.getAudioBase64(), request.getMimeType());
    }

    @PostMapping("/live/evaluate")

    public String evaluateLiveInterview(
            @RequestBody LiveInterviewEvaluateRequest request) {
        String email = authHelper.requireEmail();
        if (request.getEmail() != null && !request.getEmail().equalsIgnoreCase(email)) {
            authHelper.requireOwner(request.getEmail());
        }

        String report = aiService.evaluateLiveConversation(
                request.getCompany(),
                request.getRole(),
                request.getDurationMinutes(),
                request.isTerminatedEarly(),
                request.getViolations(),
                request.getConversation()
        );

        String transcript = formatTranscript(request.getConversation());
        String violationsText = request.getViolations() != null
                ? String.join("\n", request.getViolations())
                : "";

        interviewHistoryService.completeLiveVideo(email, transcript, report, violationsText);

        return report;
    }



    private String formatTranscript(java.util.List<ConversationMessage> conversation) {

        if (conversation == null) return "";

        return conversation.stream()

                .map(m -> m.getRole() + ": " + m.getText())

                .collect(Collectors.joining("\n\n"));

    }



    @PostMapping("/video/generate")

    public String generateVideoInterview(@RequestBody VideoInterviewRequest request) {

        String questions = aiService.generateVideoInterviewQuestions(

                request.getCompany(),

                request.getRole(),

                request.getDifficulty(),

                request.getDurationMinutes()

        );



        Interview interview = new Interview();

        interview.setEmail(request.getEmail());

        interview.setCompany(request.getCompany());

        interview.setRole(request.getRole());

        interview.setInterviewType("VIDEO");

        interview.setDurationMinutes(request.getDurationMinutes());

        interview.setQuestions(questions);

        interview.setInterviewDate(LocalDateTime.now());

        interviewRepository.save(interview);



        return questions;

    }



    @PostMapping("/video/evaluate")
    public String evaluateVideoInterview(@RequestBody VideoInterviewEvaluationRequest request) {
        String email = authHelper.requireEmail();
        if (request.getEmail() != null && !request.getEmail().equalsIgnoreCase(email)) {
            authHelper.requireOwner(request.getEmail());
        }

        String report = aiService.evaluateVideoInterview(
                request.getCompany(),
                request.getRole(),
                request.getDurationMinutes(),
                request.isTerminatedEarly(),
                request.getViolations(),
                request.getQuestions(),
                request.getAnswers()
        );

        String answersText = request.getAnswers() != null
                ? request.getAnswers().stream().collect(Collectors.joining("\n---\n"))
                : "";
        String violationsText = request.getViolations() != null
                ? String.join("\n", request.getViolations())
                : "";

        interviewRepository
                .findTopByEmailAndInterviewTypeOrderByInterviewDateDesc(email, "VIDEO")
                .ifPresent(interview -> {
                    interview.setAnswers(answersText);
                    interview.setReport(report);
                    interview.setProctoringLog(violationsText);
                    interview.setScore(com.interview.backend.util.ReportScoreUtil.extractScore(report));
                    interviewRepository.save(interview);
                });

        return report;
    }
}


