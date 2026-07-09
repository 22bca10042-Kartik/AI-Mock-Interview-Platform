package com.interview.backend.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ReportScoreUtilTest {

    @Test
    void extractScore_parsesOverallScore() {
        String report = "## Overall Score: 8/10\n## Summary\nGood job.";
        assertEquals(8, ReportScoreUtil.extractScore(report));
    }

    @Test
    void extractScore_parsesDecimalScore() {
        String report = "Overall Score: 7.5/10";
        assertEquals(8, ReportScoreUtil.extractScore(report));
    }

    @Test
    void extractScore_returnsNullWhenMissing() {
        assertNull(ReportScoreUtil.extractScore("No score here"));
        assertNull(ReportScoreUtil.extractScore(null));
    }
}
