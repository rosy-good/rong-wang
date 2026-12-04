package com.rongwang.mistake.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 复练记录行：在 rw_practice_record 基础上带出题目快照的标准答案与解析。 */
public class PracticeRow {
    private Long id, mistakeId, taskQuestionId;
    private String answerJson, correctAnswerJson, explanation;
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
    public String getCorrectAnswerJson() { return correctAnswerJson; }
    public void setCorrectAnswerJson(String value) { this.correctAnswerJson = value; }
    public String getExplanation() { return explanation; }
    public void setExplanation(String value) { this.explanation = value; }
    public Boolean getIsCorrect() { return isCorrect; }
    public void setIsCorrect(Boolean value) { this.isCorrect = value; }
    public BigDecimal getEarnedScore() { return earnedScore; }
    public void setEarnedScore(BigDecimal value) { this.earnedScore = value; }
    public LocalDateTime getPracticedAt() { return practicedAt; }
    public void setPracticedAt(LocalDateTime value) { this.practicedAt = value; }
}
