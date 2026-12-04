package com.rongwang.statistics.mapper;

import com.rongwang.statistics.model.AnswerFlagRow;
import com.rongwang.statistics.model.RepresentativeRow;
import com.rongwang.statistics.model.StudentRow;
import com.rongwang.statistics.model.SubmissionCountRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface StatisticsMapper {
    @Select("SELECT student_id FROM rw_course_member WHERE course_id=#{courseId}")
    List<Long> memberIds(@Param("courseId") long courseId);

    @Select("SELECT COUNT(*) FROM rw_course_member WHERE course_id=#{courseId}")
    long memberCount(@Param("courseId") long courseId);

    @Select("""
            SELECT u.id,u.username,u.display_name,u.student_no FROM rw_course_member m
            JOIN rw_user u ON u.id=m.student_id WHERE m.course_id=#{courseId} ORDER BY m.id LIMIT #{limit} OFFSET #{offset}
            """)
    List<StudentRow> students(@Param("courseId") long courseId, @Param("limit") int limit,
                              @Param("offset") long offset);

    @Select("SELECT student_id,COUNT(*) AS total FROM rw_submission WHERE task_id=#{taskId} GROUP BY student_id")
    List<SubmissionCountRow> submissionCounts(@Param("taskId") long taskId);

    @Select("""
            SELECT id,student_id,total_score,attempt_no FROM rw_submission WHERE task_id=#{taskId}
            ORDER BY student_id,total_score DESC,attempt_no DESC
            """)
    List<RepresentativeRow> representatives(@Param("taskId") long taskId);

    // 一次取回全部代表答卷的逐题记录，避免按学生逐条查询。
    @Select("""
            <script>
            SELECT task_question_id,is_correct FROM rw_submission_answer WHERE submission_id IN
            <foreach collection="submissionIds" item="id" open="(" separator="," close=")">#{id}</foreach>
            </script>
            """)
    List<AnswerFlagRow> answersOf(@Param("submissionIds") List<Long> submissionIds);
}
