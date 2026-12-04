package com.rongwang.mistake.model;

import java.time.LocalDateTime;

/** 错题列表行：在 rw_mistake 基础上带出题目所属课程，用于列表与详情展示。 */
public class MistakeRow {
    private Long id, courseId, questionId, lastWrongTaskQuestionId;
    private Integer wrongCount;
    private LocalDateTime lastWrongAt, masteredAt;
    private String masteryStatus;
    public Long getId() { return id; }
    public void setId(Long value) { this.id = value; }
    public Long getCourseId() { return courseId; }
    public void setCourseId(Long value) { this.courseId = value; }
    public Long getQuestionId() { return questionId; }
    public void setQuestionId(Long value) { this.questionId = value; }
    public Long getLastWrongTaskQuestionId() { return lastWrongTaskQuestionId; }
    public void setLastWrongTaskQuestionId(Long value) { this.lastWrongTaskQuestionId = value; }
    public Integer getWrongCount() { return wrongCount; }
    public void setWrongCount(Integer value) { this.wrongCount = value; }
    public LocalDateTime getLastWrongAt() { return lastWrongAt; }
    public void setLastWrongAt(LocalDateTime value) { this.lastWrongAt = value; }
    public LocalDateTime getMasteredAt() { return masteredAt; }
    public void setMasteredAt(LocalDateTime value) { this.masteredAt = value; }
    public String getMasteryStatus() { return masteryStatus; }
    public void setMasteryStatus(String value) { this.masteryStatus = value; }
}
