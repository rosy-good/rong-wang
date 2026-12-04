package com.rongwang.submission.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.rongwang.submission.model.Submission;
import com.rongwang.submission.model.SubmissionAnswerRow;
import com.rongwang.submission.model.SubmissionSummaryRow;
import org.apache.ibatis.annotations.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface SubmissionMapper extends BaseMapper<Submission> {
    @Select("SELECT id FROM rw_user WHERE id=#{id} FOR UPDATE")
    Long lockUser(@Param("id") long id);

    @Select("SELECT id,task_id,request_hash FROM rw_submission WHERE student_id=#{studentId} AND idempotency_key=#{key}")
    Submission findByIdempotency(@Param("studentId") long studentId, @Param("key") String key);

    @Select("SELECT COALESCE(MAX(attempt_no),0)+1 FROM rw_submission WHERE task_id=#{taskId} AND student_id=#{studentId}")
    Integer nextAttempt(@Param("taskId") long taskId, @Param("studentId") long studentId);

    @Insert("""
            INSERT INTO rw_submission(task_id,student_id,received_at,attempt_no,total_score,
            correct_count,question_count,idempotency_key,request_hash) VALUES
            (#{taskId},#{studentId},#{receivedAt},#{attemptNo},#{totalScore},
            #{correctCount},#{questionCount},#{idempotencyKey},#{requestHash})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insertSubmission(Submission submission);

    @Insert("""
            INSERT INTO rw_submission_answer(submission_id,task_question_id,answer_json,is_correct,earned_score)
            VALUES(#{submissionId},#{taskQuestionId},#{answerJson},#{isCorrect},#{earnedScore})
            """)
    int insertAnswer(@Param("submissionId") long submissionId, @Param("taskQuestionId") long taskQuestionId,
                     @Param("answerJson") String answerJson, @Param("isCorrect") boolean isCorrect,
                     @Param("earnedScore") BigDecimal earnedScore);

    @Insert("""
            INSERT INTO rw_mistake(student_id,question_id,last_wrong_task_question_id,
            wrong_count,last_wrong_at,mastery_status) VALUES (#{studentId},#{questionId},#{taskQuestionId},1,#{lastWrongAt},'UNMASTERED')
            ON DUPLICATE KEY UPDATE wrong_count=wrong_count+1,
            last_wrong_task_question_id=IF(VALUES(last_wrong_at)>=last_wrong_at,
                VALUES(last_wrong_task_question_id),last_wrong_task_question_id),
            last_wrong_at=GREATEST(last_wrong_at,VALUES(last_wrong_at)),
            mastery_status='UNMASTERED',mastered_at=NULL
            """)
    int upsertMistake(@Param("studentId") long studentId, @Param("questionId") long questionId,
                      @Param("taskQuestionId") long taskQuestionId, @Param("lastWrongAt") LocalDateTime lastWrongAt);

    @Select("""
            SELECT a.*,q.question_id,q.correct_answer_json,q.explanation FROM rw_submission_answer a
            JOIN rw_task_question q ON q.id=a.task_question_id
            WHERE a.submission_id=#{submissionId} ORDER BY q.position
            """)
    List<SubmissionAnswerRow> answers(@Param("submissionId") long submissionId);

    // 可选条件用 <if> 按需拼接：只有参数非空才追加 AND 子句，避免 (? IS NULL OR ...) 让
    // course_id 与 task_id 索引失效。条件值一律经 #{...} 绑定，不做字符串拼接。
    @Select("""
            <script>
            SELECT COUNT(*) FROM rw_submission s JOIN rw_task t ON t.id=s.task_id
            WHERE s.student_id=#{studentId}
            <if test="courseId != null"> AND t.course_id=#{courseId}</if>
            <if test="taskId != null"> AND s.task_id=#{taskId}</if>
            </script>
            """)
    long countStudentHistory(@Param("studentId") long studentId, @Param("courseId") Long courseId,
                             @Param("taskId") Long taskId);

    @Select("""
            <script>
            SELECT s.*, t.title AS task_title FROM rw_submission s
            JOIN rw_task t ON t.id=s.task_id
            WHERE s.student_id=#{studentId}
            <if test="courseId != null"> AND t.course_id=#{courseId}</if>
            <if test="taskId != null"> AND s.task_id=#{taskId}</if>
            ORDER BY s.id DESC LIMIT #{size} OFFSET #{offset}
            </script>
            """)
    List<SubmissionSummaryRow> studentHistory(@Param("studentId") long studentId, @Param("courseId") Long courseId,
                                              @Param("taskId") Long taskId, @Param("size") int size,
                                              @Param("offset") long offset);

    @Select("SELECT COUNT(*) FROM rw_submission WHERE task_id=#{taskId}")
    long countTaskHistory(@Param("taskId") long taskId);

    @Select("""
            SELECT s.*, t.title AS task_title FROM rw_submission s
            JOIN rw_task t ON t.id=s.task_id
            WHERE s.task_id=#{taskId} ORDER BY s.id DESC LIMIT #{size} OFFSET #{offset}
            """)
    List<SubmissionSummaryRow> taskHistory(@Param("taskId") long taskId, @Param("size") int size,
                                           @Param("offset") long offset);
}
