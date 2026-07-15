package com.interview.backend.exception;

public class PlanLimitException extends RuntimeException {

    private final String upgradeHint;

    public PlanLimitException(String message, String upgradeHint) {
        super(message);
        this.upgradeHint = upgradeHint;
    }

    public String getUpgradeHint() {
        return upgradeHint;
    }
}
