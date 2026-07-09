package com.interview.backend.dto;

public class LiveInterviewResponse {

    private String message;
    private boolean shouldEnd;
    /** "theory" for spoken answers, "coding" when candidate should write code */
    private String questionType = "theory";
    /** Preferred language when questionType is coding (e.g. python, java) */
    private String codeLanguage = "python";

    public LiveInterviewResponse() {
    }

    public LiveInterviewResponse(String message, boolean shouldEnd) {
        this.message = message;
        this.shouldEnd = shouldEnd;
    }

    public LiveInterviewResponse(String message, boolean shouldEnd, String questionType, String codeLanguage) {
        this.message = message;
        this.shouldEnd = shouldEnd;
        this.questionType = questionType != null ? questionType : "theory";
        this.codeLanguage = codeLanguage != null ? codeLanguage : "python";
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public boolean isShouldEnd() {
        return shouldEnd;
    }

    public void setShouldEnd(boolean shouldEnd) {
        this.shouldEnd = shouldEnd;
    }

    public String getQuestionType() {
        return questionType;
    }

    public void setQuestionType(String questionType) {
        this.questionType = questionType;
    }

    public String getCodeLanguage() {
        return codeLanguage;
    }

    public void setCodeLanguage(String codeLanguage) {
        this.codeLanguage = codeLanguage;
    }
}
