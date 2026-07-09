package com.interview.backend.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

@Service
public class CodingService {

    @Autowired
    private AIService aiService;

    private final ObjectMapper mapper = new ObjectMapper();

    public String generateQuestions(
            String company,
            String topic,
            String difficulty,
            int count) {

        String topicText = (topic != null && !topic.trim().isEmpty())
                ? topic.trim()
                : "Data Structures and Algorithms";

        String prompt =
                "You are a technical interviewer at " + company + ".\n" +
                "Generate exactly " + count + " " + difficulty +
                " coding interview problems on the topic: " + topicText + ".\n" +
                "Problems should be suitable for " + company + " interviews and focused on " + topicText + ".\n\n" +
                "Return ONLY valid JSON (no markdown fences) as an array. Each element:\n" +
                "{\n" +
                "  \"title\": \"Problem name\",\n" +
                "  \"statement\": \"Full problem description\",\n" +
                "  \"examples\": [\n" +
                "    {\"input\": \"...\", \"output\": \"...\", \"explanation\": \"...\"}\n" +
                "  ],\n" +
                "  \"constraints\": [\"constraint1\", \"constraint2\"],\n" +
                "  \"testCases\": [\n" +
                "    {\"id\": 1, \"input\": \"...\", \"expectedOutput\": \"...\", \"isSample\": true},\n" +
                "    {\"id\": 2, \"input\": \"...\", \"expectedOutput\": \"...\", \"isSample\": false}\n" +
                "  ]\n" +
                "}\n\n" +
                "Rules:\n" +
                "- Each problem must have exactly 2 sample examples and 4 test cases (2 sample visible, 2 hidden).\n" +
                "- testCases with isSample=true should match the examples.\n" +
                "- Problems must be distinct, focused on " + topicText + ", and solvable in 20-30 minutes.\n" +
                "- Return JSON array only, no extra text.";

        String raw = aiService.callAI(prompt);
        return cleanJson(raw);
    }

    public String runTestCases(
            String problemJson,
            String code,
            String language,
            List<Map<String, Object>> testCases) {

        try {
            String testCasesJson = mapper.writeValueAsString(testCases);

            String prompt =
                    "You are a code execution judge. Evaluate if the candidate's code " +
                    "produces the correct output for EACH test case.\n" +
                    "Language: " + language + "\n\n" +
                    "Problem:\n" + problemJson + "\n\n" +
                    "Code:\n```" + language + "\n" + code + "\n```\n\n" +
                    "Test cases:\n" + testCasesJson + "\n\n" +
                    "Return ONLY valid JSON array (no markdown). Each element:\n" +
                    "{\n" +
                    "  \"id\": 1,\n" +
                    "  \"input\": \"...\",\n" +
                    "  \"expectedOutput\": \"...\",\n" +
                    "  \"actualOutput\": \"what the code would output or 'Error'\",\n" +
                    "  \"passed\": true,\n" +
                    "  \"isSample\": true\n" +
                    "}\n\n" +
                    "Be strict. If code is empty or incomplete, all tests fail.";

            String raw = aiService.callAI(prompt);
            return cleanJson(raw);
        } catch (Exception e) {
            return "[]";
        }
    }

    public String evaluateSession(
            String company,
            String topic,
            String difficulty,
            List<Map<String, Object>> questions,
            List<String> codes,
            List<List<Map<String, Object>>> allTestResults) {

        StringBuilder prompt = new StringBuilder();
        prompt.append("You are evaluating a coding interview session for ")
                .append(company)
                .append(" (").append(difficulty).append(" level, topic: ")
                .append(topic != null && !topic.isBlank() ? topic : "General DSA")
                .append(").\n\n");

        for (int i = 0; i < questions.size(); i++) {
            prompt.append("--- Question ").append(i + 1).append(" ---\n");
            try {
                prompt.append(mapper.writeValueAsString(questions.get(i))).append("\n");
            } catch (Exception e) {
                prompt.append(questions.get(i)).append("\n");
            }

            String code = i < codes.size() && codes.get(i) != null ? codes.get(i) : "(no code submitted)";
            prompt.append("Submitted code:\n```\n").append(code).append("\n```\n");

            if (i < allTestResults.size() && allTestResults.get(i) != null) {
                try {
                    prompt.append("Test results:\n")
                            .append(mapper.writeValueAsString(allTestResults.get(i)))
                            .append("\n");
                } catch (Exception ignored) {
                }
            } else {
                prompt.append("Test results: Not run or skipped\n");
            }
            prompt.append("\n");
        }

        prompt.append("""
                Generate a comprehensive session report in Markdown:

                ## Overall Score: X/10

                ## Session Summary
                (2-3 sentences on overall performance)

                ## Question-by-Question Results
                For EACH question:
                ### Q[N]: [title]
                **Status:** Correct / Partially Correct / Incorrect / Skipped
                **Tests Passed:** X/Y
                **Feedback:** (brief specific feedback)

                ## Strengths
                - (bullet points)

                ## Areas to Improve
                - (bullet points)

                ## Recommendations
                1. (numbered action items)

                ## Hiring Verdict
                (Strong Hire / Hire / Maybe / No Hire with brief reason)
                """);

        return aiService.callAI(prompt.toString());
    }

    private String cleanJson(String raw) {
        if (raw == null) return "[]";
        String cleaned = raw.trim();
        if (cleaned.startsWith("```")) {
            cleaned = cleaned.replaceAll("^```(?:json)?\\s*", "");
            cleaned = cleaned.replaceAll("\\s*```$", "");
        }
        return cleaned.trim();
    }
}
