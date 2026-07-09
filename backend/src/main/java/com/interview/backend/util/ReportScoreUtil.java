package com.interview.backend.util;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class ReportScoreUtil {

    private static final Pattern SCORE_PATTERN = Pattern.compile(
            "(?:overall\\s+)?score[:\\s]*(\\d+(?:\\.\\d+)?)\\s*/\\s*10",
            Pattern.CASE_INSENSITIVE);

    private ReportScoreUtil() {
    }

    public static Integer extractScore(String report) {
        if (report == null || report.isBlank()) {
            return null;
        }
        Matcher matcher = SCORE_PATTERN.matcher(report);
        if (matcher.find()) {
            double value = Double.parseDouble(matcher.group(1));
            return (int) Math.round(Math.min(10, Math.max(0, value)));
        }
        return null;
    }
}
