package com.rongwang.submission.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 提交历史行：在 rw_submission 基础上带出任务标题。 */
public class SubmissionSummaryRow {
    private Long id, taskId, studentId;
    private Integer attemptNo, correctCount, questionCount;
    private LocalDateTime submittedAt;
    private BigDecimal totalScore;
    private String taskTitle;
    public Long getId() { return id; }
    public void setId(Long value) { this.id = value; }
    public Long getTaskId() { return taskId; }
    public void setTaskId(Long value) { this.taskId = value; }
    public Long getStudentId() { return studentId; }
    public void setStudentId(Long value) { this.studentId = value; }
    public Integer getAttemptNo() { return attemptNo; }
    public void setAttemptNo(Integer value) { this.attemptNo = value; }
    public Integer getCorrectCount() { return correctCount; }
    public void setCorrectCount(Integer value) { this.correctCount = value; }
    public Integer getQuestionCount() { return questionCount; }
    public void setQuestionCount(Integer value) { this.questionCount = value; }
    public LocalDateTime getSubmittedAt() { return submittedAt; }
    public void setSubmittedAt(LocalDateTime value) { this.submittedAt = value; }
    public BigDecimal getTotalScore() { return totalScore; }
    public void setTotalScore(BigDecimal value) { this.totalScore = value; }
    public String getTaskTitle() { return taskTitle; }
    public void setTaskTitle(String value) { this.taskTitle = value; }
}
