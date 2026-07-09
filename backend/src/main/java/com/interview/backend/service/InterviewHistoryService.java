package com.interview.backend.service;

import com.interview.backend.entity.Interview;
import com.interview.backend.repository.InterviewRepository;
import com.interview.backend.util.ReportScoreUtil;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class InterviewHistoryService {

    private final InterviewRepository interviewRepository;
    private final ObjectMapper objectMapper;

    public InterviewHistoryService(InterviewRepository interviewRepository, ObjectMapper objectMapper) {
        this.interviewRepository = interviewRepository;
        this.objectMapper = objectMapper;
    }

    public Interview startTextPractice(String email, String role, String questions) {
        Interview interview = new Interview();
        interview.setEmail(email);
        interview.setRole(role);
        interview.setInterviewType("TEXT_PRACTICE");
        interview.setQuestions(questions);
        interview.setInterviewDate(LocalDateTime.now());
        return interviewRepository.save(interview);
    }

    public void completeTextPractice(String email, List<String> questions, List<String> answers, String report) {
        interviewRepository
                .findTopByEmailAndReportIsNullOrderByInterviewDateDesc(email)
                .ifPresentOrElse(
                        interview -> updateWithEvaluation(interview, formatQa(questions, answers), report),
                        () -> {
                            Interview interview = new Interview();
                            interview.setEmail(email);
                            interview.setInterviewType("TEXT_PRACTICE");
                            interview.setQuestions(joinLines(questions));
                            interview.setInterviewDate(LocalDateTime.now());
                            updateWithEvaluation(interview, formatQa(questions, answers), report);
                        });
    }

    public Interview startLiveVideo(
            String email,
            String company,
            String role,
            Integer durationMinutes,
            String openingMessage) {
        Interview interview = new Interview();
        interview.setEmail(email);
        interview.setCompany(company);
        interview.setRole(role);
        interview.setInterviewType("LIVE_VIDEO");
        interview.setDurationMinutes(durationMinutes);
        interview.setQuestions(openingMessage);
        interview.setInterviewDate(LocalDateTime.now());
        return interviewRepository.save(interview);
    }

    public void completeLiveVideo(String email, String transcript, String report, String violations) {
        interviewRepository
                .findTopByEmailAndInterviewTypeAndReportIsNullOrderByInterviewDateDesc(email, "LIVE_VIDEO")
                .ifPresent(interview -> {
                    interview.setAnswers(transcript);
                    interview.setReport(report);
                    interview.setProctoringLog(violations);
                    interview.setScore(ReportScoreUtil.extractScore(report));
                    interviewRepository.save(interview);
                });
    }

    public void saveCodingSession(
            String email,
            String company,
            String topic,
            String difficulty,
            Object questions,
            List<String> codes,
            Object allTestResults,
            String report) {
        Interview interview = new Interview();
        interview.setEmail(email);
        interview.setCompany(company);
        interview.setRole(topic);
        interview.setInterviewType("CODING");
        interview.setQuestions(toJson(questions));
        interview.setAnswers(toJson(codes));
        interview.setProctoringLog(toJson(allTestResults));
        interview.setReport(report);
        interview.setScore(ReportScoreUtil.extractScore(report));
        interview.setInterviewDate(LocalDateTime.now());
        interviewRepository.save(interview);
    }

    private void updateWithEvaluation(Interview interview, String answers, String report) {
        interview.setAnswers(answers);
        interview.setReport(report);
        interview.setScore(ReportScoreUtil.extractScore(report));
        interviewRepository.save(interview);
    }

    private String formatQa(List<String> questions, List<String> answers) {
        StringBuilder sb = new StringBuilder();
        int count = Math.max(
                questions != null ? questions.size() : 0,
                answers != null ? answers.size() : 0);
        for (int i = 0; i < count; i++) {
            String q = questions != null && i < questions.size() ? questions.get(i) : "";
            String a = answers != null && i < answers.size() ? answers.get(i) : "";
            sb.append("Q").append(i + 1).append(": ").append(q).append("\n");
            sb.append("A").append(i + 1).append(": ").append(a).append("\n\n");
        }
        return sb.toString().trim();
    }

    private String joinLines(List<String> lines) {
        if (lines == null || lines.isEmpty()) {
            return "";
        }
        return String.join("\n", lines);
    }

    private String toJson(Object value) {
        if (value == null) {
            return "";
        }
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            return String.valueOf(value);
        }
    }
}
