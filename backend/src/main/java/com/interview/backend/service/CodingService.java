package com.interview.backend.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.backend.coding.FunctionSignature;
import com.interview.backend.coding.ProblemValidator;
import com.interview.backend.entity.CodingProblem;
import com.interview.backend.repository.CodingProblemRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class CodingService {

    private static final Logger log = LoggerFactory.getLogger(CodingService.class);

    @Autowired
    private AIService aiService;

    @Autowired
    private CodingProblemRepository problemRepository;

    @Autowired
    private JudgeService judgeService;

    @Autowired
    private ProblemValidator validator;

    private final ObjectMapper mapper = new ObjectMapper();

    /**
     * Generates problems, stores them with their test cases, and returns only the
     * public half. Hidden test inputs and answers stay in the database — the browser
     * receives an id it can run against, never the data that decides the verdict.
     *
     * Anything the judge could not run — an unsupported type, arguments that do not
     * match the parameters, hidden cases that merely repeat the samples — is thrown
     * away and asked for again, so a candidate never opens an unsolvable problem.
     */
    public String generateQuestions(
            String company,
            String topic,
            String difficulty,
            int count,
            String ownerEmail) {

        String topicText = (topic != null && !topic.trim().isEmpty())
                ? topic.trim()
                : "Data Structures and Algorithms";

        List<JsonNode> usable = new ArrayList<>();
        Set<String> seenTitles = new HashSet<>();

        for (int round = 0; round < 2 && usable.size() < count; round++) {
            int missing = count - usable.size();
            String raw = cleanJson(aiService.callAI(
                    prompt(company, topicText, difficulty, missing, round > 0)));

            for (JsonNode problem : parseProblems(raw)) {
                List<String> faults = validator.problemsWith(problem);
                if (!faults.isEmpty()) {
                    log.info("Discarding generated problem '{}': {}",
                            problem.path("title").asText("untitled"), faults);
                    continue;
                }
                if (!seenTitles.add(problem.path("title").asText("").toLowerCase())) {
                    continue;
                }
                usable.add(problem);
                if (usable.size() == count) {
                    break;
                }
            }
        }

        if (usable.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Could not prepare a solvable problem set just now. Please try again.");
        }
        if (usable.size() < count) {
            log.info("Returning {} of {} requested coding problems", usable.size(), count);
        }

        try {
            ArrayNode publicView = mapper.createArrayNode();
            for (JsonNode problem : usable) {
                publicView.add(persistAndStrip(problem, ownerEmail));
            }
            return mapper.writeValueAsString(publicView);
        } catch (Exception e) {
            log.warn("Could not store generated problems: {}", e.getMessage());
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Could not prepare the coding round just now. Please try again.");
        }
    }

    private List<JsonNode> parseProblems(String raw) {
        List<JsonNode> problems = new ArrayList<>();
        try {
            JsonNode node = mapper.readTree(raw);
            if (node.isArray()) {
                node.forEach(problems::add);
            } else if (node.isObject()) {
                problems.add(node);
            }
        } catch (Exception e) {
            log.warn("Generated problems were not valid JSON: {}", e.getMessage());
        }
        return problems;
    }

    private String prompt(String company, String topicText, String difficulty,
                          int count, boolean retry) {
        String base =
                "You are a technical interviewer at " + company + ".\n" +
                "Generate exactly " + count + " " + difficulty +
                " coding interview problems on the topic: " + topicText + ".\n" +
                "These run on a LeetCode-style judge: the candidate implements ONE function, " +
                "and the judge calls it with each test case's arguments.\n\n" +
                "Return ONLY valid JSON (no markdown fences) as an array. Each element:\n" +
                "{\n" +
                "  \"title\": \"Problem name\",\n" +
                "  \"statement\": \"Full problem description\",\n" +
                "  \"functionName\": \"camelCaseName\",\n" +
                "  \"returnType\": \"int\",\n" +
                "  \"params\": [\n" +
                "    {\"name\": \"nums\", \"type\": \"int[]\"},\n" +
                "    {\"name\": \"k\", \"type\": \"int\"}\n" +
                "  ],\n" +
                "  \"examples\": [\n" +
                "    {\"input\": \"nums = [1,2,3], k = 2\", \"output\": \"5\", \"explanation\": \"...\"}\n" +
                "  ],\n" +
                "  \"constraints\": [\"1 <= nums.length <= 1000\"],\n" +
                "  \"testCases\": [\n" +
                "    {\"args\": [[1,2,3,-1,4,5], 3], \"expected\": 8, \"isSample\": true},\n" +
                "    {\"args\": [[10,5,2,7,1,9], 3], \"expected\": 17, \"isSample\": false}\n" +
                "  ]\n" +
                "}\n\n" +
                "Rules:\n" +
                "- Allowed types ONLY: int, long, double, boolean, string, int[], long[], " +
                "double[], boolean[], string[], int[][], string[][].\n" +
                "- NEVER use linked lists, trees, graphs, custom classes such as TreeNode or " +
                "ListNode, dictionaries, or any type not in that list. Model such problems " +
                "with arrays instead, or choose a different problem.\n" +
                "- \"args\" MUST be a JSON array whose entries match \"params\" in order and type.\n" +
                "- \"expected\" MUST be a JSON value of the declared returnType, not a string " +
                "description.\n" +
                "- Provide at least 6 test cases: exactly 2 with isSample=true, the rest hidden.\n" +
                "- Every test case must have DIFFERENT arguments. Hidden cases must not repeat " +
                "the samples, and must include edge cases such as negative numbers, single " +
                "elements, and boundary sizes, so a hardcoded answer cannot pass.\n" +
                "- Do not include a main function, input parsing, or printing in the problem.\n" +
                "- Problems must be distinct, focused on " + topicText + ", solvable in 20-30 minutes.\n" +
                "- Return JSON array only, no extra text.";

        if (retry) {
            base += "\n\nThe previous attempt was rejected by the judge. Be strict: use only " +
                    "the allowed types, make every \"args\" array match \"params\" exactly, " +
                    "give every test case different arguments, and make \"expected\" a plain " +
                    "JSON value.";
        }
        return base;
    }

    /** Saves the full problem and returns the version the frontend is allowed to see. */
    private ObjectNode persistAndStrip(JsonNode problem, String ownerEmail) throws Exception {
        FunctionSignature signature = FunctionSignature.from(problem);

        CodingProblem entity = new CodingProblem();
        entity.setOwnerEmail(ownerEmail);
        entity.setTitle(text(problem, "title", "Untitled problem"));
        entity.setStatement(text(problem, "statement", ""));
        entity.setExamplesJson(jsonOf(problem.get("examples")));
        entity.setConstraintsJson(jsonOf(problem.get("constraints")));
        entity.setFunctionName(signature.functionName());
        entity.setReturnType(signature.returnType().wireName());
        entity.setParamsJson(jsonOf(problem.get("params")));
        entity.setTestCasesJson(jsonOf(problem.get("testCases")));
        entity.setTimeLimitMs(5000);
        entity.setMemoryLimitKb(128000);
        problemRepository.save(entity);

        ObjectNode out = mapper.createObjectNode();
        out.put("id", entity.getId());
        out.put("title", entity.getTitle());
        out.put("statement", entity.getStatement());
        out.set("examples", problem.get("examples") == null
                ? mapper.createArrayNode() : problem.get("examples"));
        out.set("constraints", problem.get("constraints") == null
                ? mapper.createArrayNode() : problem.get("constraints"));
        out.put("functionName", signature.functionName());
        out.put("returnType", signature.returnType().wireName());
        out.set("params", problem.get("params") == null
                ? mapper.createArrayNode() : problem.get("params"));

        // Starter code for every language this signature can be expressed in.
        ObjectNode starters = mapper.createObjectNode();
        judgeService.starterCodeFor(signature).forEach(starters::put);
        out.set("starterCode", starters);

        // Sample cases only, and only so the candidate can see what Run will check.
        ArrayNode samples = mapper.createArrayNode();
        JsonNode testCases = problem.get("testCases");
        if (testCases != null && testCases.isArray()) {
            int index = 0;
            for (JsonNode testCase : testCases) {
                if (testCase.path("isSample").asBoolean(false)) {
                    ObjectNode sample = mapper.createObjectNode();
                    sample.put("id", index + 1);
                    sample.set("args", testCase.get("args"));
                    sample.set("expected", testCase.get("expected"));
                    samples.add(sample);
                }
                index++;
            }
        }
        out.set("sampleTestCases", samples);
        out.put("hiddenTestCount", countHidden(testCases));
        return out;
    }

    private int countHidden(JsonNode testCases) {
        if (testCases == null || !testCases.isArray()) {
            return 0;
        }
        int hidden = 0;
        for (JsonNode testCase : testCases) {
            if (!testCase.path("isSample").asBoolean(false)) {
                hidden++;
            }
        }
        return hidden;
    }

    private String jsonOf(JsonNode node) throws Exception {
        return node == null ? "[]" : mapper.writeValueAsString(node);
    }

    private String text(JsonNode node, String field, String fallback) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? fallback : value.asText();
    }

    public String evaluateSession(
            String company,
            String topic,
            String difficulty,
            List<Map<String, Object>> questions,
            List<String> codes,
            List<Object> allTestResults) {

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
                    prompt.append("Judge results (these came from real execution, trust them):\n")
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
