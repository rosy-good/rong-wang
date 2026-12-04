package com.rongwang.mistake.model;

import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;

@TableName("rw_mistake")
public class Mistake {
    private Long id, studentId, questionId, lastWrongTaskQuestionId;
    private Integer wrongCount;
    private LocalDateTime lastWrongAt, masteredAt, createdAt, updatedAt;
    private String masteryStatus;
    public Long getId() { return id; }
    public void setId(Long value) { this.id = value; }
    public Long getStudentId() { return studentId; }
    public void setStudentId(Long value) { this.studentId = value; }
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
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime value) { this.createdAt = value; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime value) { this.updatedAt = value; }
    public String getMasteryStatus() { return masteryStatus; }
    public void setMasteryStatus(String value) { this.masteryStatus = value; }
}
