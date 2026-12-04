package com.rongwang.statistics.model;

/** 每位学生的提交次数行。 */
public class SubmissionCountRow {
    private Long studentId;
    private Integer total;
    public Long getStudentId() { return studentId; }
    public void setStudentId(Long value) { this.studentId = value; }
    public Integer getTotal() { return total; }
    public void setTotal(Integer value) { this.total = value; }
}
