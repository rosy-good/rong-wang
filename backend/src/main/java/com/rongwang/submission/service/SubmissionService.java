package com.rongwang.submission.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rongwang.auth.model.UserRole;
import com.rongwang.auth.session.LoginUser;
import com.rongwang.common.api.PageResponse;
import com.rongwang.common.exception.ApiException;
import com.rongwang.course.service.CourseService;
import com.rongwang.submission.dto.SubmissionDtos.*;
import com.rongwang.submission.mapper.SubmissionMapper;
import com.rongwang.submission.model.Submission;
import com.rongwang.submission.model.SubmissionAnswerRow;
import com.rongwang.submission.model.SubmissionSummaryRow;
import com.rongwang.task.mapper.TaskMapper;
import com.rongwang.task.model.Task;
import com.rongwang.task.model.TaskQuestion;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.*;
import java.util.*;

@Service
public class SubmissionService {
    private static final ZoneId ZONE=ZoneId.of("Asia/Shanghai");
    private final SubmissionMapper submissions;
    private final TaskMapper tasks;
    private final CourseService courses;
    private final ObjectMapper json;
    private final AnswerGrader grader;
    public SubmissionService(SubmissionMapper submissions,TaskMapper tasks,CourseService courses,ObjectMapper json,AnswerGrader grader) {
        this.submissions=submissions; this.tasks=tasks; this.courses=courses; this.json=json; this.grader=grader;
    }

    @Transactional
    public SubmitOutcome submit(LoginUser user,long taskId,String key,SubmitRequest body,LocalDateTime receivedAt) {
        requireStudent(user);
        // 在首次数据库一致性读之前串行化同一学生的提交，避免 REPEATABLE READ 旧视图。
        submissions.lockUser(user.id());
        Task task=tasks.selectById(taskId);
        if(task==null || !"PUBLISHED".equals(task.getStatus())) throw notFound();
        courses.studentDetail(user,task.getCourseId());
        if(key==null || key.isBlank() || key.length()>100) throw invalid("Idempotency-Key 必须为 1 到 100 字符");
        String hash=hash(taskId,body);
        // 已验证当前任务与成员权限后，查找成功幂等请求。
        Submission old=submissions.findByIdempotency(user.id(),key);
        if(old!=null) {
            if(old.getTaskId()!=taskId || !hash.equals(old.getRequestHash())) throw conflict();
            return new SubmitOutcome(result(old.getId()),false);
        }
        if(task.getDeadlineAt()==null || !receivedAt.isBefore(task.getDeadlineAt()))
            throw new ApiException(HttpStatus.CONFLICT,"TASK_EXPIRED","任务已截止，不能新提交");
        List<TaskQuestion> questions=tasks.questions(taskId);
        if(questions.isEmpty()) throw invalid("任务没有题目");
        Map<Long,TaskQuestion> byId=new HashMap<>();
        for(TaskQuestion q:questions) byId.put(q.getId(),q);
        Map<Long,List<String>> answers=new HashMap<>();
        if(body!=null && body.answers()!=null) for(AnswerInput item:body.answers()) {
            if(item==null) throw invalid("答案条目不能为空");
            long id=positive(item.taskQuestionId());
            if(!byId.containsKey(id) || answers.containsKey(id)) throw invalid("题号不属于任务或重复");
            answers.put(id,item.selectedOptions()==null?List.of():item.selectedOptions());
        }
        List<Judged> judged=new ArrayList<>();
        BigDecimal total=BigDecimal.ZERO;
        int correctCount=0;
        for(TaskQuestion q:questions) {
            List<String> selected=answers.getOrDefault(q.getId(),List.of());
            AnswerGrader.Grade grade=grader.grade(q,selected);
            judged.add(new Judged(q,grade.selected(),grade.correct(),grade.earned()));
            total=total.add(grade.earned());
            if(grade.correct()) correctCount++;
        }
        Integer next=submissions.nextAttempt(taskId,user.id());
        Submission submission=new Submission();
        submission.setTaskId(taskId); submission.setStudentId(user.id()); submission.setReceivedAt(receivedAt);
        submission.setAttemptNo(next); submission.setTotalScore(total); submission.setCorrectCount(correctCount);
        submission.setQuestionCount(questions.size()); submission.setIdempotencyKey(key); submission.setRequestHash(hash);
        submissions.insertSubmission(submission);
        long submissionId=Objects.requireNonNull(submission.getId());
        for(Judged answer:judged) {
            TaskQuestion q=answer.question();
            submissions.insertAnswer(submissionId,q.getId(),write(answer.selected()),answer.correct(),answer.earned());
            if(!answer.correct()) submissions.upsertMistake(user.id(),q.getQuestionId(),q.getId(),receivedAt);
        }
        return new SubmitOutcome(result(submissionId),true);
    }

    public SubmissionResult studentDetail(LoginUser user,long id) {
        requireStudent(user);
        Submission header=header(id);
        if(header.getStudentId()!=user.id()) throw notFound();
        return result(id);
    }
    public SubmissionResult teacherDetail(LoginUser user,long id) {
        Submission header=header(id);
        Task task=tasks.selectById(header.getTaskId());
        courses.teacherDetail(user,task.getCourseId());
        return result(id);
    }
    public PageResponse<SubmissionSummary> studentHistory(LoginUser user,Long courseId,Long taskId,int page,int size) {
        requireStudent(user);
        long offset=offset(page,size);
        long count=submissions.countStudentHistory(user.id(),courseId,taskId);
        List<SubmissionSummary> rows=submissions.studentHistory(user.id(),courseId,taskId,size,offset).stream()
                .map(SubmissionService::summary).toList();
        return new PageResponse<>(rows,count);
    }
    public PageResponse<SubmissionSummary> teacherHistory(LoginUser user,long taskId,int page,int size) {
        Task task=tasks.selectById(taskId);
        if(task==null) throw notFound();
        courses.teacherDetail(user,task.getCourseId());
        long offset=offset(page,size);
        long count=submissions.countTaskHistory(taskId);
        List<SubmissionSummary> rows=submissions.taskHistory(taskId,size,offset).stream()
                .map(SubmissionService::summary).toList();
        return new PageResponse<>(rows,count);
    }
    private static SubmissionSummary summary(SubmissionSummaryRow row) {
        return new SubmissionSummary(row.getId().toString(),row.getTaskId().toString(),
                row.getStudentId().toString(),row.getAttemptNo(),
                row.getSubmittedAt().atZone(ZONE).toOffsetDateTime().toString(),
                row.getTotalScore().toPlainString(),row.getCorrectCount(),row.getQuestionCount(),
                row.getTaskTitle());
    }
    private SubmissionResult result(long id) {
        Submission header=header(id);
        long taskId=header.getTaskId();
        long studentId=header.getStudentId();
        Long representative=tasks.representative(taskId,studentId);
        BigDecimal best=representative==null?null:tasks.submissionScore(representative);
        List<AnswerResult> answers=submissions.answers(id).stream().map(this::answer).toList();
        return new SubmissionResult(Long.toString(id),Long.toString(taskId),Long.toString(studentId),
                header.getAttemptNo(),header.getReceivedAt().atZone(ZONE).toOffsetDateTime().toString(),
                header.getTotalScore().toPlainString(),header.getCorrectCount(),header.getQuestionCount(),
                best==null?null:best.toPlainString(),representative==null?null:representative.toString(),answers);
    }
    private AnswerResult answer(SubmissionAnswerRow row) {
        return new AnswerResult(row.getTaskQuestionId().toString(),row.getQuestionId().toString(),
                read(row.getAnswerJson(),new TypeReference<List<String>>(){}),
                Boolean.TRUE.equals(row.getIsCorrect()),row.getEarnedScore().toPlainString(),
                read(row.getCorrectAnswerJson(),new TypeReference<List<String>>(){}),
                row.getExplanation());
    }
    private Submission header(long id) {
        Submission header=submissions.selectById(id);
        if(header==null) throw notFound();
        return header;
    }
    private String hash(long taskId,SubmitRequest body) {
        try {
            Map<String,Object> canonical=new TreeMap<>();
            canonical.put("taskId",taskId);
            List<Map<String,Object>> items=new ArrayList<>();
            if(body!=null && body.answers()!=null) for(AnswerInput a:body.answers()) {
                if(a==null) throw invalid("答案条目不能为空");
                Map<String,Object> item=new TreeMap<>();
                item.put("taskQuestionId",a.taskQuestionId());
                List<String> options=new ArrayList<>(a.selectedOptions()==null?List.of():a.selectedOptions());
                options.sort(Comparator.nullsFirst(String::compareTo));
                if(!options.isEmpty()) {
                    item.put("selectedOptions",options); items.add(item);
                }
            }
            items.sort(Comparator.comparing(x->String.valueOf(x.get("taskQuestionId"))));
            canonical.put("answers",items);
            byte[] digest=MessageDigest.getInstance("SHA-256").digest(json.writeValueAsBytes(canonical));
            return HexFormat.of().formatHex(digest);
        } catch(JsonProcessingException|NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
    private record Judged(TaskQuestion question,List<String> selected,boolean correct,BigDecimal earned) {}
    private <T>T read(String text,TypeReference<T> type) {
        try { return json.readValue(text,type); }
        catch(JsonProcessingException e) { throw new IllegalStateException("历史 JSON 数据损坏",e); }
    }
    private String write(Object value) {
        try {return json.writeValueAsString(value);}
        catch(JsonProcessingException e) {throw new IllegalStateException(e);}
    }
    private long positive(String value) {
        try {long id=Long.parseLong(value); if(id>0)return id;} catch(Exception ignored){}
        throw invalid("题目 ID 不正确");
    }
    private long offset(int page,int size) {
        if(page<1 || size<1 || size>100) throw invalid("page 至少为 1，size 为 1 到 100");
        return ((long)page-1)*size;
    }
    private void requireStudent(LoginUser user) {
        if(user.role()!=UserRole.STUDENT) throw new ApiException(HttpStatus.FORBIDDEN,"ROLE_FORBIDDEN","仅学生可提交或查看本人答卷");
    }
    private ApiException invalid(String m) {return new ApiException(HttpStatus.BAD_REQUEST,"INVALID_SUBMISSION",m);}
    private ApiException notFound() {return new ApiException(HttpStatus.NOT_FOUND,"SUBMISSION_NOT_FOUND","答卷不存在或不可访问");}
    private ApiException conflict() {return new ApiException(HttpStatus.CONFLICT,"IDEMPOTENCY_CONFLICT","该请求标识已用于其他内容");}
}
