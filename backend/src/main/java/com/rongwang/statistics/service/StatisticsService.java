package com.rongwang.statistics.service;

import com.rongwang.auth.session.LoginUser;
import com.rongwang.common.api.PageResponse;
import com.rongwang.common.exception.ApiException;
import com.rongwang.course.service.CourseService;
import com.rongwang.statistics.dto.StatisticsDtos.*;
import com.rongwang.statistics.mapper.StatisticsMapper;
import com.rongwang.statistics.model.AnswerFlagRow;
import com.rongwang.statistics.model.RepresentativeRow;
import com.rongwang.statistics.model.StudentRow;
import com.rongwang.statistics.model.SubmissionCountRow;
import com.rongwang.task.mapper.TaskMapper;
import com.rongwang.task.model.Task;
import com.rongwang.task.model.TaskQuestion;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import java.math.*;
import java.util.*;

@Service
public class StatisticsService {
    private final StatisticsMapper stats;
    private final TaskMapper tasks;
    private final CourseService courses;
    public StatisticsService(StatisticsMapper stats,TaskMapper tasks,CourseService courses) {
        this.stats=stats; this.tasks=tasks; this.courses=courses;
    }
    public TaskStatistics statistics(LoginUser user,long taskId) {
        Task task=owned(user,taskId);
        List<Long> members=stats.memberIds(task.getCourseId());
        Map<Long,Representative> representatives=representatives(taskId,new HashSet<>(members));
        long submitted=representatives.size();
        List<TaskQuestion> questions=tasks.questions(taskId);
        Map<Long,Integer> correctByQuestion=new HashMap<>();
        long correctTotal=0;
        BigDecimal scoreTotal=BigDecimal.ZERO;
        for(Representative representative:representatives.values()) {
            scoreTotal=scoreTotal.add(representative.score());
        }
        // 一次取回全部代表答卷的逐题记录，避免按学生逐条查询。
        List<AnswerFlagRow> answers=answersOf(representatives.values().stream().map(Representative::id).toList());
        for(AnswerFlagRow answer:answers) if(Boolean.TRUE.equals(answer.getIsCorrect())) {
            correctTotal++; correctByQuestion.merge(answer.getTaskQuestionId(),1,Integer::sum);
        }
        List<QuestionStatistic> byQuestion=questions.stream().map(q->new QuestionStatistic(
                q.getId().toString(),correctByQuestion.getOrDefault(q.getId(),0),
                percentage(correctByQuestion.getOrDefault(q.getId(),0),submitted))).toList();
        return new TaskStatistics(members.size(),submitted,percentage(submitted,members.size()),
                submitted==0?null:scoreTotal.divide(BigDecimal.valueOf(submitted),2,RoundingMode.HALF_UP).toPlainString(),
                correctTotal,questions.size(),percentage(correctTotal,submitted*questions.size()),byQuestion);
    }
    public PageResponse<StudentStatus> students(LoginUser user,long taskId,int page,int size) {
        Task task=owned(user,taskId);
        if(page<1 || size<1 || size>100)
            throw new ApiException(HttpStatus.BAD_REQUEST,"INVALID_PAGE","page 至少为 1，size 为 1 到 100");
        long count=stats.memberCount(task.getCourseId());
        List<StudentRow> rows=stats.students(task.getCourseId(),size,((long)page-1)*size);
        Map<Long,Representative> reps=representatives(taskId,rows.stream()
                .map(StudentRow::getId).collect(java.util.stream.Collectors.toSet()));
        Map<Long,Integer> submissionCounts=countsByStudent(taskId);
        List<StudentStatus> items=new ArrayList<>();
        for(StudentRow row:rows) {
            long id=row.getId();
            Representative r=reps.get(id);
            int submissions=submissionCounts.getOrDefault(id,0);
            items.add(new StudentStatus(Long.toString(id),row.getUsername(),
                    row.getDisplayName(),row.getStudentNo(),submissions,
                    r==null?null:r.score().toPlainString(),r==null?null:Long.toString(r.id())));
        }
        return new PageResponse<>(items,count);
    }
    private List<AnswerFlagRow> answersOf(List<Long> submissionIds) {
        if(submissionIds.isEmpty()) return List.of();
        return stats.answersOf(submissionIds);
    }
    private Map<Long,Integer> countsByStudent(long taskId) {
        Map<Long,Integer> counts=new HashMap<>();
        for(SubmissionCountRow row:stats.submissionCounts(taskId)) counts.put(row.getStudentId(),row.getTotal());
        return counts;
    }
    private Map<Long,Representative> representatives(long taskId,Set<Long> allowed) {
        Map<Long,Representative> result=new HashMap<>();
        if(allowed.isEmpty()) return result;
        for(RepresentativeRow row:stats.representatives(taskId)) {
            if(allowed.contains(row.getStudentId())) result.putIfAbsent(row.getStudentId(),
                    new Representative(row.getId(),row.getTotalScore()));
        }
        return result;
    }
    private Task owned(LoginUser user,long id) {
        Task task=tasks.selectById(id);
        if(task==null) throw new ApiException(HttpStatus.NOT_FOUND,"TASK_NOT_FOUND","任务不存在或不可访问");
        courses.teacherDetail(user,task.getCourseId());
        return task;
    }
    private String percentage(long numerator,long denominator) {
        if(denominator==0)return null;
        return BigDecimal.valueOf(numerator).multiply(BigDecimal.valueOf(100))
                .divide(BigDecimal.valueOf(denominator),2,RoundingMode.HALF_UP).toPlainString();
    }
    private record Representative(long id,BigDecimal score) {}
}
