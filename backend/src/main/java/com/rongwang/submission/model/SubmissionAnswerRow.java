package com.rongwang.submission.model;

import java.math.BigDecimal;

/** 答卷逐题行：在 rw_submission_answer 基础上带出题目快照的题号、标准答案与解析。 */
public class SubmissionAnswerRow {
    private Long taskQuestionId, questionId;
    private String answerJson, correctAnswerJson, explanation;
    private Boolean isCorrect;
    private BigDecimal earnedScore;
    public Long getTaskQuestionId() { return taskQuestionId; }
    public void setTaskQuestionId(Long value) { this.taskQuestionId = value; }
    public Long getQuestionId() { return questionId; }
    public void setQuestionId(Long value) { this.questionId = value; }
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
}
