package com.interview.backend.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.interview.backend.dto.ConversationMessage;
import com.interview.backend.dto.GeminiRequest;
import com.interview.backend.dto.LiveInterviewResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.List;

@Service
public class AIService {

    @Value("${gemini.api.key}")
    private String apiKey;

    @Autowired
    private RestTemplate restTemplate;

    public String generateQuestions(
            String company,
            String role,
            String difficulty,
            int count) {

        String prompt =
                "Generate exactly " + count + " " + difficulty +
                " level technical interview questions for a " + role +
                " position at " + company + ".\n" +
                "Style the questions like that company's interview bar where appropriate.\n" +
                "Return only numbered questions, one per line. No extra commentary.";

        return callAI(prompt);
    }

    public String generateVideoInterviewQuestions(
            String company,
            String role,
            String difficulty,
            int durationMinutes) {

        int count = questionCountForDuration(durationMinutes);

        String prompt = """
                You are designing a realistic job interview for a major tech company.
                
                Company: %s
                Role: %s
                Difficulty: %s
                Interview duration: %d minutes
                Number of questions: %d
                
                Generate exactly %d interview questions mixing:
                - Technical/role-specific questions (60%%)
                - Behavioral questions using STAR method (25%%)
                - Company culture & motivation questions (15%%)
                
                Tailor questions to how %s actually interviews for %s roles.
                Make questions challenging and realistic for %s difficulty.
                
                Return ONLY numbered questions, one per line. No headers or commentary.
                """.formatted(
                company, role, difficulty, durationMinutes, count, count,
                company, role, difficulty);

        return callAI(prompt);
    }

    public String evaluateVideoInterview(
            String company,
            String role,
            int durationMinutes,
            boolean terminatedEarly,
            List<String> violations,
            List<String> questions,
            List<String> answers) {

        boolean empty = true;
        for (String ans : answers) {
            if (ans != null && !ans.trim().isEmpty()) {
                empty = false;
                break;
            }
        }

        String violationSummary = (violations == null || violations.isEmpty())
                ? "No proctoring violations recorded."
                : String.join("; ", violations);

        if (empty && terminatedEarly) {
            return """
                    ## Overall Score: 0/10

                    ## Executive Summary
                    The video interview was **terminated early** due to proctoring violations. No meaningful answers were evaluated.

                    ## Integrity & Proctoring Review
                    **Status:** FAILED
                    **Violations:** %s

                    ## Final Verdict
                    **Disqualified** — Professional interview standards require staying in fullscreen, keeping this tab active, and not switching away from the session.
                    """.formatted(violationSummary);
        }

        StringBuilder prompt = new StringBuilder();
        prompt.append("You are a senior hiring manager at ").append(company).append(" evaluating a video interview.\n");
        prompt.append("Role: ").append(role).append("\n");
        prompt.append("Scheduled duration: ").append(durationMinutes).append(" minutes\n");
        prompt.append("Terminated early: ").append(terminatedEarly).append("\n");
        prompt.append("Proctoring violations: ").append(violationSummary).append("\n");
        prompt.append("Current year: 2026\n\n");

        for (int i = 0; i < questions.size(); i++) {
            prompt.append("### Question ").append(i + 1).append("\n");
            prompt.append(questions.get(i)).append("\n\n");
            prompt.append("**Candidate Answer:**\n");
            if (i < answers.size() && answers.get(i) != null && !answers.get(i).trim().isEmpty()) {
                prompt.append(answers.get(i)).append("\n");
            } else {
                prompt.append("(No answer provided)\n");
            }
            prompt.append("\n---\n\n");
        }

        prompt.append("""
                Generate a comprehensive VIDEO INTERVIEW evaluation report in Markdown with EXACTLY these sections:

                ## Overall Score: X/10

                ## Executive Summary
                (3-4 sentences on overall performance for this %s %s role)

                ## Integrity & Proctoring Review
                **Violations recorded:** (list and assess impact on credibility)
                **Professional conduct:** (Pass / Concern / Fail)

                ## Question-by-Question Review
                For EACH question:
                ### Q[N]: [topic]
                **Your Answer:** [summary]
                **Feedback:** [specific feedback]
                **Score:** X/10

                ## Communication & Presence
                (Assess clarity, confidence, structure — video interview skills)

                ## Technical Competency
                (Role-specific knowledge demonstrated)

                ## Strengths
                - (4-5 bullets)

                ## Areas to Improve
                - (4-5 bullets)

                ## Actionable Recommendations
                1. (5 concrete next steps for %s interview prep)

                ## Hiring Verdict
                (Strong Hire / Hire / Maybe / No Hire — with 2-3 sentence justification for %s)

                Rules:
                - Penalize proctoring violations in score and verdict.
                - Reference %s interview bar specifically.
                - Use Markdown. Be honest and specific. Under 1000 words.
                """.formatted(company, role, company, company, company));

        return callAI(prompt.toString());
    }

    public LiveInterviewResponse startLiveInterview(
            String company,
            String role,
            String difficulty,
            int durationMinutes,
            String candidateName) {

        int targetQuestions = questionCountForDuration(durationMinutes);
        int codingSlots = Math.max(1, targetQuestions / 3);
        String name = (candidateName != null && !candidateName.isBlank())
                ? candidateName.trim()
                : "there";

        String prompt = """
                You are a senior hiring manager at %s conducting a LIVE %d-minute video interview for a %s role (%s difficulty).
                This is a real-time video call — you speak aloud and the candidate answers by voice (no typing for theory questions).
                The candidate's real name is: %s

                TIME PLAN for this %d-minute session:
                - Target ~%d main topics/questions total so the interview finishes naturally before time runs out.
                - First 2 minutes: brief greeting and intro question (behavioral).
                - Middle: mix behavioral, technical theory, and %d coding problem(s) for SDE-style roles.
                - Final 3 minutes: wrap-up only — thank candidate, ask if they have questions, close professionally.
                - Pace yourself: do NOT rush all questions in the first half.

                Start now. Speak naturally like a real interviewer on a video call.
                Greet %s by name, introduce yourself as Alex (hiring manager at %s),
                mention this is a %d-minute interview for the %s role, then ask your FIRST opening question.

                CRITICAL for SPEAK:
                - Write real spoken words only. Do NOT use brackets, placeholders, or templates.
                - NEVER write [candidate name], [name], [My name], [position], [company], or any square-bracket tags.
                - Use the real name "%s" when greeting.
                - Example of good SPEAK: "Hi %s, thanks for joining today. I'm Alex, the hiring manager at Google for this Software Engineer interview. We'll talk for about 30 minutes. To start, could you briefly walk me through your background?"

                Respond in EXACTLY this format (no other text):

                SPEAK:
                Your actual greeting and first question in natural sentences.

                TYPE:
                theory

                END:
                no
                """.formatted(company, durationMinutes, role, difficulty, name,
                durationMinutes, targetQuestions, codingSlots, name, company, durationMinutes, role,
                name, name);

        return sanitizeLiveSpeak(parseLiveResponse(callAI(prompt)), name);
    }

    public LiveInterviewResponse processLiveTurn(
            String company,
            String role,
            String difficulty,
            int durationMinutes,
            int timeRemainingSeconds,
            String candidateAnswer,
            List<ConversationMessage> conversation,
            String candidateName) {

        int minutesLeft = Math.max(0, timeRemainingSeconds / 60);
        boolean timeLow = timeRemainingSeconds <= 120;
        boolean mustEnd = timeRemainingSeconds <= 60;
        int targetQuestions = questionCountForDuration(durationMinutes);
        int candidateTurns = countCandidateTurns(conversation);
        String pacing = buildPacingGuide(durationMinutes, timeRemainingSeconds, conversation);
        String name = (candidateName != null && !candidateName.isBlank())
                ? candidateName.trim()
                : "there";

        StringBuilder prompt = new StringBuilder();
        prompt.append("You are a senior hiring manager at ").append(company);
        prompt.append(" conducting a LIVE video interview for ").append(role);
        prompt.append(" (").append(difficulty).append(" difficulty).\n");
        prompt.append("Candidate's name: ").append(name).append("\n");
        prompt.append(pacing).append("\n");
        prompt.append("Candidate answers so far: ").append(candidateTurns);
        prompt.append(" / ~").append(targetQuestions).append(" target topics.\n\n");
        prompt.append("CONVERSATION SO FAR:\n");

        if (conversation != null) {
            for (ConversationMessage msg : conversation) {
                String label = "interviewer".equalsIgnoreCase(msg.getRole())
                        ? "Interviewer" : "Candidate";
                prompt.append(label).append(": ").append(msg.getText()).append("\n");
            }
        }

        prompt.append("\nThe candidate just answered:\n\"")
                .append(candidateAnswer != null ? candidateAnswer.trim() : "")
                .append("\"\n\n");

        if (candidateAnswer != null && candidateAnswer.trim().startsWith("[Coding — clarification]")) {
            prompt.append("""
                    This is a CODING clarification (not a final code submission). Examples: language preference, constraints, approach.
                    - Answer briefly in SPEAK (1-2 sentences). Always acknowledge language requests explicitly.
                    - Keep TYPE: coding. Set LANG to the language they requested (java, python, javascript, cpp).
                    - Do NOT ask a new question or repeat the full problem.
                    - Set END: no unless under 60 seconds remain.

                    """);
        }

        prompt.append("""
                Behave like a REAL live interviewer on a video call:
                - Acknowledge what they said naturally (1-2 sentences). React to their actual words.
                - Never use brackets or placeholders like [candidate name], [name], [company], [position] in SPEAK — only real sentences.
                - If they said "I don't know" or similar, do NOT repeat the same question. Simplify, give a hint, or move on.
                - If partial answer, brief follow-up OR transition to next topic.
                - For theory/behavioral: candidate speaks — never ask them to type.
                - For coding: set TYPE to coding, describe the problem clearly in SPEAK, candidate will write code in an editor.
                - If candidate asks to use a different language (e.g. Java instead of Python), agree briefly in SPEAK and set LANG to their choice. Keep TYPE: coding. Do not repeat the whole problem.
                - If candidate asks a clarification during coding (language, approach, constraints), answer briefly and let them continue coding.
                - Only ask a coding question when appropriate for the role and time budget remains (coding needs ~8-12 min).
                - Keep spoken parts under 70 words. Sound human.

                Respond in EXACTLY this format:

                SPEAK:
                What you say aloud next (real sentences, no brackets)

                TYPE:
                theory or coding

                LANG:
                python or java or javascript or cpp (only when TYPE is coding, else write none)

                END:
                yes or no
                """);

        if (timeLow && !mustEnd) {
            prompt.append("\nUnder 2 minutes left — move toward closing. Light questions only.\n");
        }
        if (mustEnd) {
            prompt.append("\nUnder 60 seconds — set END: yes. Give a warm professional closing. Do NOT ask new questions.\n");
        } else {
            prompt.append("\nIMPORTANT: Set END: no — the interview still has plenty of time. Do NOT end early.\n");
        }

        LiveInterviewResponse response = sanitizeLiveSpeak(
                parseLiveResponse(callAI(prompt.toString())), name);
        if (timeRemainingSeconds > 60) {
            response.setShouldEnd(false);
        }
        return response;
    }

    private LiveInterviewResponse sanitizeLiveSpeak(LiveInterviewResponse response, String candidateName) {
        if (response == null) return null;
        String name = (candidateName != null && !candidateName.isBlank()) ? candidateName.trim() : "there";
        String speak = response.getMessage();
        if (speak == null || speak.isBlank()) return response;

        speak = speak
                .replaceAll("(?i)\\[\\s*candidate[\\s_-]*name\\s*\\]", name)
                .replaceAll("(?i)\\[\\s*your[\\s_-]*name\\s*\\]", name)
                .replaceAll("(?i)\\[\\s*name\\s*\\]", name)
                .replaceAll("(?i)\\[\\s*my[\\s_-]*name\\s*\\]", "Alex")
                .replaceAll("(?i)\\[\\s*interviewer[\\s_-]*name\\s*\\]", "Alex")
                .replaceAll("(?i)\\[\\s*company\\s*\\]", "the company")
                .replaceAll("(?i)\\[\\s*position\\s*\\]", "this role")
                .replaceAll("(?i)\\[\\s*role\\s*\\]", "this role")
                .replaceAll("\\[[^\\]]{1,40}\\]", "")
                .replaceAll("\\s{2,}", " ")
                .trim();
        response.setMessage(speak);
        return response;
    }

    private int countCandidateTurns(List<ConversationMessage> conversation) {
        if (conversation == null) return 0;
        int count = 0;
        for (ConversationMessage msg : conversation) {
            if ("candidate".equalsIgnoreCase(msg.getRole())) count++;
        }
        return count;
    }

    private String buildPacingGuide(int durationMinutes, int timeRemainingSeconds, List<ConversationMessage> conversation) {
        int totalSeconds = durationMinutes * 60;
        int elapsedSeconds = Math.max(0, totalSeconds - timeRemainingSeconds);
        int elapsedPct = totalSeconds > 0 ? (elapsedSeconds * 100) / totalSeconds : 0;
        int targetQuestions = questionCountForDuration(durationMinutes);
        int candidateTurns = countCandidateTurns(conversation);
        int minutesLeft = timeRemainingSeconds / 60;
        int avgSecPerTopic = targetQuestions > 0 ? totalSeconds / targetQuestions : 300;

        String phase;
        if (timeRemainingSeconds <= 180) {
            phase = "WRAP_UP — finish gracefully, no heavy new topics";
        } else if (elapsedPct < 12) {
            phase = "INTRO — greeting and warm-up";
        } else if (elapsedPct < 70) {
            phase = "MAIN — core questions at steady pace";
        } else {
            phase = "CLOSING — last 1-2 lighter questions then wrap";
        }

        return String.format("""
                TIME BUDGET (pace so interview ends on time):
                - Total: %d min | Elapsed: ~%d%% | Remaining: %d min (%d sec)
                - Target ~%d topics for this session | Completed: %d
                - ~%d seconds average per topic including their answer
                - Current phase: %s
                """,
                durationMinutes, elapsedPct, minutesLeft, timeRemainingSeconds,
                targetQuestions, candidateTurns, avgSecPerTopic, phase);
    }

    public String evaluateLiveConversation(
            String company,
            String role,
            int durationMinutes,
            boolean terminatedEarly,
            List<String> violations,
            List<ConversationMessage> conversation) {

        String violationSummary = (violations == null || violations.isEmpty())
                ? "No proctoring violations."
                : String.join("; ", violations);

        if (conversation == null || conversation.size() < 2) {
            return """
                    ## Overall Score: 0/10
                    ## Executive Summary
                    The live interview had insufficient conversation to evaluate.
                    ## Final Verdict
                    **Incomplete** — participate in the full dialogue to receive feedback.
                    """;
        }

        StringBuilder prompt = new StringBuilder();
        prompt.append("Evaluate this LIVE conversational interview transcript.\n");
        prompt.append("Company: ").append(company).append("\n");
        prompt.append("Role: ").append(role).append("\n");
        prompt.append("Duration: ").append(durationMinutes).append(" minutes\n");
        prompt.append("Terminated early: ").append(terminatedEarly).append("\n");
        prompt.append("Violations: ").append(violationSummary).append("\n\n");
        prompt.append("TRANSCRIPT:\n");

        for (ConversationMessage msg : conversation) {
            String label = "interviewer".equalsIgnoreCase(msg.getRole())
                    ? "Interviewer" : "Candidate";
            prompt.append("**").append(label).append(":** ").append(msg.getText()).append("\n\n");
        }

        prompt.append("""
                Generate a Markdown evaluation with:
                ## Overall Score: X/10
                ## Executive Summary
                ## Conversation Highlights
                ## Communication & Presence
                ## Technical / Role Competency
                ## Strengths
                ## Areas to Improve
                ## Actionable Recommendations
                ## Hiring Verdict
                Reference actual things they said. Penalize violations if any.
                """);

        return callAI(prompt.toString());
    }

    private LiveInterviewResponse parseLiveResponse(String raw) {
        if (raw == null || raw.isBlank()) {
            return new LiveInterviewResponse(
                    "Let's continue. Could you tell me more about your experience?",
                    false, "theory", "python");
        }

        String speak = raw;
        boolean shouldEnd = false;
        String questionType = "theory";
        String codeLanguage = "python";

        int speakIdx = indexOfLabel(raw, "SPEAK:");
        int typeIdx = indexOfLabel(raw, "TYPE:");
        int langIdx = indexOfLabel(raw, "LANG:");
        int endIdx = indexOfLabel(raw, "END:");

        if (speakIdx >= 0) {
            int textStart = speakIdx + 6;
            int textEnd = nextSectionEnd(raw, textStart, typeIdx, langIdx, endIdx);
            speak = raw.substring(textStart, textEnd).trim();
        }

        if (typeIdx >= 0) {
            int textStart = typeIdx + 5;
            int textEnd = nextSectionEnd(raw, textStart, langIdx, endIdx);
            String typeVal = raw.substring(textStart, textEnd).trim().toLowerCase();
            if (typeVal.contains("coding") || typeVal.contains("code")) {
                questionType = "coding";
            } else {
                questionType = "theory";
            }
        }

        if (langIdx >= 0) {
            int textStart = langIdx + 5;
            int textEnd = endIdx > langIdx ? endIdx : raw.length();
            String langVal = raw.substring(textStart, textEnd).trim().toLowerCase();
            if (!langVal.isBlank() && !langVal.equals("none") && !langVal.equals("n/a")) {
                codeLanguage = normalizeCodeLanguage(langVal);
            }
        }

        if (endIdx >= 0) {
            String endVal = raw.substring(endIdx + 4).trim().toLowerCase();
            shouldEnd = endVal.startsWith("yes");
        }

        if (speak.isBlank()) {
            speak = raw.replaceAll("(?i)SPEAK:", "").replaceAll("(?i)TYPE:.*", "")
                    .replaceAll("(?i)LANG:.*", "").replaceAll("(?i)END:.*", "").trim();
        }

        return new LiveInterviewResponse(speak, shouldEnd, questionType, codeLanguage);
    }

    private int indexOfLabel(String raw, String label) {
        return raw.toUpperCase().indexOf(label.toUpperCase());
    }

    private int nextSectionEnd(String raw, int after, int... labelIndices) {
        int end = raw.length();
        for (int idx : labelIndices) {
            if (idx > after && idx < end) {
                end = idx;
            }
        }
        return end;
    }

    private String normalizeCodeLanguage(String lang) {
        if (lang.contains("java") && !lang.contains("javascript")) return "java";
        if (lang.contains("python") || lang.contains("py")) return "python";
        if (lang.contains("javascript") || lang.contains("js")) return "javascript";
        if (lang.contains("cpp") || lang.contains("c++")) return "cpp";
        if (lang.equals("c")) return "c";
        return lang.split("\\s+")[0];
    }

    private int questionCountForDuration(int durationMinutes) {
        return switch (durationMinutes) {
            case 15 -> 4;
            case 30 -> 6;
            case 45 -> 8;
            case 60 -> 10;
            default -> Math.max(4, durationMinutes / 5);
        };
    }

    public String evaluateAnswers(
            String role,
            List<String> questions,
            List<String> answers) {

        boolean empty = true;
        for (String ans : answers) {
            if (ans != null && !ans.trim().isEmpty()) {
                empty = false;
                break;
            }
        }

        if (empty) {
            return """
                    ## Overall Score: 0/10

                    ## Executive Summary
                    No answers were submitted during this interview session.

                    ## Question-by-Question Review
                    All questions were left unanswered.

                    ## Strengths
                    - None identified — complete the interview to receive feedback.

                    ## Areas to Improve
                    - Answer every question, even briefly, to demonstrate your knowledge.
                    - Prepare talking points for common **%s** interview topics.
                    - Practice structuring answers using the STAR method.

                    ## Actionable Recommendations
                    1. Re-attempt the interview and answer each question thoughtfully.
                    2. Research top interview questions for **%s** roles.
                    3. Practice explaining your experience with concrete examples.

                    ## Final Verdict
                    **Incomplete** — Interview cannot be evaluated without submitted answers.
                    """.formatted(role != null ? role : "target", role != null ? role : "target");
        }

        StringBuilder prompt = new StringBuilder();
        prompt.append("You are a senior technical interviewer evaluating a mock interview.\n");
        prompt.append("Role: ").append(role != null ? role : "Software Engineer").append("\n");
        prompt.append("Current year: 2026\n\n");
        prompt.append("Review each Q&A pair below, then produce a detailed evaluation report.\n");
        prompt.append("Use clear, encouraging but honest language. Be specific — reference actual answers.\n\n");
        prompt.append("---\n\n");

        for (int i = 0; i < questions.size(); i++) {
            prompt.append("### Question ").append(i + 1).append("\n");
            prompt.append(questions.get(i)).append("\n\n");
            prompt.append("**Candidate Answer:**\n");
            if (i < answers.size() && answers.get(i) != null && !answers.get(i).trim().isEmpty()) {
                prompt.append(answers.get(i)).append("\n");
            } else {
                prompt.append("(No answer provided)\n");
            }
            prompt.append("\n---\n\n");
        }

        prompt.append("""
                Now generate a comprehensive evaluation report in Markdown with EXACTLY these sections:

                ## Overall Score: X/10

                ## Executive Summary
                (2-3 sentences summarizing overall performance)

                ## Question-by-Question Review
                For EACH question, include:
                ### Q[N]: [brief question topic]
                **Your Answer:** [summarize what they said]
                **Feedback:** [specific constructive feedback]
                **Score:** X/10

                ## Strengths
                - (3-5 bullet points of what they did well)

                ## Areas to Improve
                - (3-5 bullet points with specific gaps)

                ## Actionable Recommendations
                1. (numbered list of 3-5 concrete next steps)

                ## Final Verdict
                (1-2 sentences: Hire / Maybe / Needs Practice with brief justification)

                Rules:
                - Use Markdown formatting (headers, bold, bullet lists).
                - Penalize missing or empty answers heavily.
                - Be specific — don't give generic advice.
                - Keep total length under 800 words.
                """);

        return callAI(prompt.toString());
    }

    public String transcribeAudio(String audioBase64, String mimeType) {
        if (audioBase64 == null || audioBase64.isBlank()) {
            return "";
        }

        String mime = (mimeType == null || mimeType.isBlank()) ? "audio/webm" : mimeType;

        GeminiRequest.Part audioPart = GeminiRequest.Part.fromAudio(mime, audioBase64.trim());
        GeminiRequest.Part promptPart = GeminiRequest.Part.fromText("""
                Transcribe the candidate's spoken interview answer from this audio.
                Return ONLY the exact words they said — no labels, no commentary.
                Handle any accent or pronunciation. If unclear, write your best guess.
                If there is no speech, return an empty string.
                """);

        GeminiRequest.Content content = new GeminiRequest.Content(List.of(audioPart, promptPart));
        GeminiRequest request = new GeminiRequest(List.of(content));

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        HttpEntity<GeminiRequest> entity = new HttpEntity<>(request, headers);

        String url = "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key="
                + apiKey;

        try {
            ResponseEntity<String> response = restTemplate.postForEntity(url, entity, String.class);
            ObjectMapper mapper = new ObjectMapper();
            JsonNode root = mapper.readTree(response.getBody());
            String text = root.path("candidates").get(0).path("content").path("parts").get(0).path("text").asText("");
            return text.trim();
        } catch (Exception e) {
            e.printStackTrace();
            return "";
        }
    }

    public String callAI(String prompt) {

        GeminiRequest.Part part =
                new GeminiRequest.Part(prompt);

        GeminiRequest.Content content =
                new GeminiRequest.Content(
                        List.of(part)
                );

        GeminiRequest request =
                new GeminiRequest(
                        List.of(content)
                );

        HttpHeaders headers =
                new HttpHeaders();

        headers.setContentType(
                MediaType.APPLICATION_JSON
        );

        HttpEntity<GeminiRequest> entity =
                new HttpEntity<>(
                        request,
                        headers
                );

        String url =
                "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key="
                        + apiKey;

        ResponseEntity<String> response =
                restTemplate.postForEntity(
                        url,
                        entity,
                        String.class
                );

        try {

            ObjectMapper mapper =
                    new ObjectMapper();

            JsonNode root =
                    mapper.readTree(
                            response.getBody()
                    );

            return root
                    .path("candidates")
                    .get(0)
                    .path("content")
                    .path("parts")
                    .get(0)
                    .path("text")
                    .asText();

        } catch (Exception e) {
            e.printStackTrace();
            return "Error parsing AI response";
        }
    }
}
