package com.rongwang.mistake.model;

import com.baomidou.mybatisplus.annotation.TableName;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@TableName("rw_practice_record")
public class PracticeRecord {
    private Long id, mistakeId, taskQuestionId;
    private String answerJson, idempotencyKey, requestHash;
    private Boolean isCorrect;
    private BigDecimal earnedScore;
    private LocalDateTime practicedAt;
    public Long getId() { return id; }
    public void setId(Long value) { this.id = value; }
    public Long getMistakeId() { return mistakeId; }
    public void setMistakeId(Long value) { this.mistakeId = value; }
    public Long getTaskQuestionId() { return taskQuestionId; }
    public void setTaskQuestionId(Long value) { this.taskQuestionId = value; }
    public String getAnswerJson() { return answerJson; }
    public void setAnswerJson(String value) { this.answerJson = value; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public void setIdempotencyKey(String value) { this.idempotencyKey = value; }
    public String getRequestHash() { return requestHash; }
    public void setRequestHash(String value) { this.requestHash = value; }
    public Boolean getIsCorrect() { return isCorrect; }
    public void setIsCorrect(Boolean value) { this.isCorrect = value; }
    public BigDecimal getEarnedScore() { return earnedScore; }
    public void setEarnedScore(BigDecimal value) { this.earnedScore = value; }
    public LocalDateTime getPracticedAt() { return practicedAt; }
    public void setPracticedAt(LocalDateTime value) { this.practicedAt = value; }
}
