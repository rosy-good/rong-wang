package com.rongwang.statistics.model;

/** 代表答卷的逐题结果行：只取判分需要的题号与是否正确。 */
public class AnswerFlagRow {
    private Long taskQuestionId;
    private Boolean isCorrect;
    public Long getTaskQuestionId() { return taskQuestionId; }
    public void setTaskQuestionId(Long value) { this.taskQuestionId = value; }
    public Boolean getIsCorrect() { return isCorrect; }
    public void setIsCorrect(Boolean value) { this.isCorrect = value; }
}
