package com.rongwang.submission.model;

import com.baomidou.mybatisplus.annotation.TableName;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@TableName("rw_submission")
public class Submission {
    private Long id, taskId, studentId;
    private LocalDateTime receivedAt, submittedAt;
    private Integer attemptNo, correctCount, questionCount;
    private BigDecimal totalScore;
    private String idempotencyKey, requestHash;
    public Long getId() { return id; }
    public void setId(Long value) { this.id = value; }
    public Long getTaskId() { return taskId; }
    public void setTaskId(Long value) { this.taskId = value; }
    public Long getStudentId() { return studentId; }
    public void setStudentId(Long value) { this.studentId = value; }
    public LocalDateTime getReceivedAt() { return receivedAt; }
    public void setReceivedAt(LocalDateTime value) { this.receivedAt = value; }
    public LocalDateTime getSubmittedAt() { return submittedAt; }
    public void setSubmittedAt(LocalDateTime value) { this.submittedAt = value; }
    public Integer getAttemptNo() { return attemptNo; }
    public void setAttemptNo(Integer value) { this.attemptNo = value; }
    public Integer getCorrectCount() { return correctCount; }
    public void setCorrectCount(Integer value) { this.correctCount = value; }
    public Integer getQuestionCount() { return questionCount; }
    public void setQuestionCount(Integer value) { this.questionCount = value; }
    public BigDecimal getTotalScore() { return totalScore; }
    public void setTotalScore(BigDecimal value) { this.totalScore = value; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public void setIdempotencyKey(String value) { this.idempotencyKey = value; }
    public String getRequestHash() { return requestHash; }
    public void setRequestHash(String value) { this.requestHash = value; }
}
