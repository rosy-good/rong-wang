package com.rongwang.statistics.model;

/** 课程成员行：统计页按成员列出学生基本信息。 */
public class StudentRow {
    private Long id;
    private String username, displayName, studentNo;
    public Long getId() { return id; }
    public void setId(Long value) { this.id = value; }
    public String getUsername() { return username; }
    public void setUsername(String value) { this.username = value; }
    public String getDisplayName() { return displayName; }
    public void setDisplayName(String value) { this.displayName = value; }
    public String getStudentNo() { return studentNo; }
    public void setStudentNo(String value) { this.studentNo = value; }
}
