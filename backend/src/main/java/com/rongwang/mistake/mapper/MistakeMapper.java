package com.rongwang.mistake.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.rongwang.mistake.model.Mistake;
import com.rongwang.mistake.model.MistakeRow;
import com.rongwang.mistake.model.PracticeRecord;
import com.rongwang.mistake.model.PracticeRow;
import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
public interface MistakeMapper extends BaseMapper<Mistake> {
    // 可选条件用 <if> 按需拼接：只有参数非空才追加 AND 子句，避免 (? IS NULL OR ...) 让
    // course_id 与 mastery_status 索引失效。条件值一律经 #{...} 绑定，不做字符串拼接。
    @Select("""
            <script>
            SELECT COUNT(*) FROM rw_mistake m JOIN rw_question q ON q.id=m.question_id
            WHERE m.student_id=#{studentId}
            <if test="courseId != null"> AND q.course_id=#{courseId}</if>
            <if test="status != null"> AND m.mastery_status=#{status}</if>
            </script>
            """)
    long countList(@Param("studentId") long studentId, @Param("courseId") Long courseId,
                   @Param("status") String status);

    @Select("""
            <script>
            SELECT m.*,q.course_id FROM rw_mistake m JOIN rw_question q ON q.id=m.question_id
            WHERE m.student_id=#{studentId}
            <if test="courseId != null"> AND q.course_id=#{courseId}</if>
            <if test="status != null"> AND m.mastery_status=#{status}</if>
            ORDER BY m.last_wrong_at DESC,m.id DESC LIMIT #{size} OFFSET #{offset}
            </script>
            """)
    List<MistakeRow> list(@Param("studentId") long studentId, @Param("courseId") Long courseId,
                          @Param("status") String status, @Param("size") int size, @Param("offset") long offset);

    @Select("SELECT * FROM rw_mistake WHERE id=#{id} FOR UPDATE")
    Mistake lockById(@Param("id") long id);

    @Select("SELECT course_id FROM rw_question WHERE id=#{questionId}")
    Long courseIdOfQuestion(@Param("questionId") long questionId);

    @Update("""
            UPDATE rw_mistake SET mastery_status=#{status},
            mastered_at=CASE WHEN #{status}='MASTERED' THEN NOW(3) ELSE NULL END
            WHERE id=#{id}
            """)
    int updateMastery(@Param("id") long id, @Param("status") String status);

    @Select("SELECT id,request_hash FROM rw_practice_record WHERE mistake_id=#{mistakeId} AND idempotency_key=#{key}")
    PracticeRecord findPractice(@Param("mistakeId") long mistakeId, @Param("key") String key);

    @Insert("""
            INSERT INTO rw_practice_record(mistake_id,task_question_id,answer_json,is_correct,
            earned_score,idempotency_key,request_hash) VALUES (#{mistakeId},#{taskQuestionId},#{answerJson},
            #{isCorrect},#{earnedScore},#{idempotencyKey},#{requestHash})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insertPractice(PracticeRecord record);

    @Update("UPDATE rw_mistake SET mastery_status='MASTERED',mastered_at=NOW(3) WHERE id=#{id}")
    int markMastered(@Param("id") long id);

    @Update("""
            UPDATE rw_mistake SET wrong_count=wrong_count+1,mastery_status='UNMASTERED',
            mastered_at=NULL,last_wrong_at=NOW(3),last_wrong_task_question_id=#{snapshotId} WHERE id=#{id}
            """)
    int markWrong(@Param("snapshotId") long snapshotId, @Param("id") long id);

    @Select("SELECT COUNT(*) FROM rw_practice_record WHERE mistake_id=#{mistakeId}")
    long countPractices(@Param("mistakeId") long mistakeId);

    @Select("SELECT id FROM rw_practice_record WHERE mistake_id=#{mistakeId} ORDER BY id DESC LIMIT #{size} OFFSET #{offset}")
    List<Long> practiceIds(@Param("mistakeId") long mistakeId, @Param("size") int size, @Param("offset") long offset);

    // 整页复练记录一次取回，避免按条查询。
    @Select("""
            <script>
            SELECT p.*,q.correct_answer_json,q.explanation FROM rw_practice_record p
            JOIN rw_task_question q ON q.id=p.task_question_id WHERE p.id IN
            <foreach collection="ids" item="id" open="(" separator="," close=")">#{id}</foreach>
            ORDER BY p.id DESC
            </script>
            """)
    List<PracticeRow> practicesByIds(@Param("ids") List<Long> ids);

    @Select("""
            SELECT p.*,q.correct_answer_json,q.explanation FROM rw_practice_record p
            JOIN rw_task_question q ON q.id=p.task_question_id WHERE p.id=#{id}
            """)
    PracticeRow practiceById(@Param("id") long id);
}
