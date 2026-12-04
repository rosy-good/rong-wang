package com.rongwang.statistics.model;

import java.math.BigDecimal;

/** 提交行：按学生取代表答卷（最高分、并列取最后一次）时使用。 */
public class RepresentativeRow {
    private Long id, studentId;
    private Integer attemptNo;
    private BigDecimal totalScore;
    public Long getId() { return id; }
    public void setId(Long value) { this.id = value; }
    public Long getStudentId() { return studentId; }
    public void setStudentId(Long value) { this.studentId = value; }
    public Integer getAttemptNo() { return attemptNo; }
    public void setAttemptNo(Integer value) { this.attemptNo = value; }
    public BigDecimal getTotalScore() { return totalScore; }
    public void setTotalScore(BigDecimal value) { this.totalScore = value; }
}
