package com.interview.backend.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * A generated coding problem, kept server-side so hidden test cases never reach the
 * browser. The frontend receives an id plus the public parts; run and submit refer
 * back to this row for the tests that actually decide the verdict.
 */
@Entity
@Table(name = "coding_problems")
public class CodingProblem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String ownerEmail;

    private String title;

    @Lob
    @Column(columnDefinition = "TEXT")
    private String statement;

    @Lob
    @Column(columnDefinition = "TEXT")
    private String examplesJson;

    @Lob
    @Column(columnDefinition = "TEXT")
    private String constraintsJson;

    private String functionName;

    private String returnType;

    @Lob
    @Column(columnDefinition = "TEXT")
    private String paramsJson;

    /** Every test case, sample and hidden. Never serialised to the frontend. */
    @Lob
    @Column(columnDefinition = "TEXT")
    private String testCasesJson;

    private Integer timeLimitMs;

    private Integer memoryLimitKb;

    private LocalDateTime createdAt = LocalDateTime.now();

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getOwnerEmail() { return ownerEmail; }
    public void setOwnerEmail(String ownerEmail) { this.ownerEmail = ownerEmail; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getStatement() { return statement; }
    public void setStatement(String statement) { this.statement = statement; }

    public String getExamplesJson() { return examplesJson; }
    public void setExamplesJson(String examplesJson) { this.examplesJson = examplesJson; }

    public String getConstraintsJson() { return constraintsJson; }
    public void setConstraintsJson(String constraintsJson) { this.constraintsJson = constraintsJson; }

    public String getFunctionName() { return functionName; }
    public void setFunctionName(String functionName) { this.functionName = functionName; }

    public String getReturnType() { return returnType; }
    public void setReturnType(String returnType) { this.returnType = returnType; }

    public String getParamsJson() { return paramsJson; }
    public void setParamsJson(String paramsJson) { this.paramsJson = paramsJson; }

    public String getTestCasesJson() { return testCasesJson; }
    public void setTestCasesJson(String testCasesJson) { this.testCasesJson = testCasesJson; }

    public Integer getTimeLimitMs() { return timeLimitMs; }
    public void setTimeLimitMs(Integer timeLimitMs) { this.timeLimitMs = timeLimitMs; }

    public Integer getMemoryLimitKb() { return memoryLimitKb; }
    public void setMemoryLimitKb(Integer memoryLimitKb) { this.memoryLimitKb = memoryLimitKb; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
