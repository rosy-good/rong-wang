package com.rongwang.mistake.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rongwang.auth.model.UserRole;
import com.rongwang.auth.session.LoginUser;
import com.rongwang.common.api.PageResponse;
import com.rongwang.common.exception.ApiException;
import com.rongwang.mistake.dto.MistakeDtos.*;
import com.rongwang.mistake.mapper.MistakeMapper;
import com.rongwang.mistake.model.Mistake;
import com.rongwang.mistake.model.MistakeRow;
import com.rongwang.mistake.model.PracticeRecord;
import com.rongwang.mistake.model.PracticeRow;
import com.rongwang.question.dto.QuestionDtos.Option;
import com.rongwang.submission.service.AnswerGrader;
import com.rongwang.task.mapper.TaskMapper;
import com.rongwang.task.model.TaskQuestion;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.*;
import java.util.*;

@Service
public class MistakeService {
    private static final ZoneId ZONE=ZoneId.of("Asia/Shanghai");
    private final MistakeMapper mistakes;
    private final TaskMapper tasks;
    private final ObjectMapper json;
    private final AnswerGrader grader;
    public MistakeService(MistakeMapper mistakes,TaskMapper tasks,ObjectMapper json,AnswerGrader grader) {
        this.mistakes=mistakes; this.tasks=tasks; this.json=json; this.grader=grader;
    }
    public PageResponse<MistakeView> list(LoginUser user,Long courseId,String status,int page,int size) {
        student(user); long offset=offset(page,size);
        if(status!=null && !Set.of("MASTERED","UNMASTERED").contains(status)) throw invalid("掌握状态不正确");
        long count=mistakes.countList(user.id(),courseId,status);
        List<MistakeView> rows=mistakes.list(user.id(),courseId,status,size,offset).stream()
                .map(MistakeService::view).toList();
        return new PageResponse<>(rows,count);
    }
    public MistakeDetail detail(LoginUser user,long id) {
        Mistake mistake=owned(user,id,false);
        TaskQuestion snapshot=snapshot(mistake.getLastWrongTaskQuestionId());
        return new MistakeDetail(view(mistake),snapshot.getStem(),options(snapshot),
                answer(snapshot),snapshot.getExplanation(),snapshot.getScore().toPlainString());
    }
    @Transactional
    public MistakeView mastery(LoginUser user,long id,MasteryRequest body) {
        owned(user,id,true);
        if(body==null || body.masteryStatus()==null ||
                !Set.of("MASTERED","UNMASTERED").contains(body.masteryStatus()))
            throw invalid("掌握状态必须为 MASTERED 或 UNMASTERED");
        mistakes.updateMastery(id,body.masteryStatus());
        return view(owned(user,id,false));
    }
    public PracticeQuestion question(LoginUser user,long id) {
        Mistake mistake=owned(user,id,false);
        TaskQuestion q=snapshot(mistake.getLastWrongTaskQuestionId());
        return new PracticeQuestion(q.getId().toString(),q.getStem(),q.getType(),options(q),q.getScore().toPlainString());
    }
    @Transactional
    public PracticeOutcome practice(LoginUser user,long id,String key,PracticeRequest body) {
        Mistake mistake=owned(user,id,true);
        if(key==null || key.isBlank() || key.length()>100) throw invalid("Idempotency-Key 必须为 1 到 100 字符");
        if(body==null || body.taskQuestionId()==null) throw invalid("请选择合法复练题目");
        long snapshotId=positive(body.taskQuestionId());
        String hash=hash(snapshotId,body.selectedOptions());
        PracticeRecord old=mistakes.findPractice(id,key);
        if(old!=null) {
            if(!hash.equals(old.getRequestHash())) throw conflict();
            return new PracticeOutcome(result(old.getId()),false);
        }
        if(snapshotId!=mistake.getLastWrongTaskQuestionId()) throw invalid("复练题目已更新，请重新获取");
        TaskQuestion q=snapshot(snapshotId);
        if(!q.getQuestionId().equals(mistake.getQuestionId())) throw invalid("复练题目来源不匹配");
        AnswerGrader.Grade grade=grader.grade(q,body.selectedOptions());
        PracticeRecord record=new PracticeRecord();
        record.setMistakeId(id); record.setTaskQuestionId(snapshotId); record.setAnswerJson(write(grade.selected()));
        record.setIsCorrect(grade.correct()); record.setEarnedScore(grade.earned());
        record.setIdempotencyKey(key); record.setRequestHash(hash);
        mistakes.insertPractice(record);
        if(grade.correct()) {
            mistakes.markMastered(id);
        } else {
            mistakes.markWrong(snapshotId,id);
        }
        return new PracticeOutcome(result(Objects.requireNonNull(record.getId())),true);
    }
    public PageResponse<PracticeResult> practices(LoginUser user,long id,int page,int size) {
        owned(user,id,false); long offset=offset(page,size);
        long count=mistakes.countPractices(id);
        List<Long> ids=mistakes.practiceIds(id,size,offset);
        if(ids.isEmpty()) return new PageResponse<>(List.of(),count);
        List<PracticeResult> rows=mistakes.practicesByIds(ids).stream().map(row->result(row)).toList();
        return new PageResponse<>(rows,count);
    }
    private PracticeResult result(long id) {
        return result(mistakes.practiceById(id));
    }
    private PracticeResult result(PracticeRow row) {
        return new PracticeResult(row.getId().toString(),row.getMistakeId().toString(),
                row.getTaskQuestionId().toString(),
                read(row.getAnswerJson(),new TypeReference<List<String>>(){}),
                Boolean.TRUE.equals(row.getIsCorrect()),row.getEarnedScore().toPlainString(),
                read(row.getCorrectAnswerJson(),new TypeReference<List<String>>(){}),
                row.getExplanation(),time(row.getPracticedAt()));
    }
    private Mistake owned(LoginUser user,long id,boolean lock) {
        student(user);
        Mistake mistake=lock?mistakes.lockById(id):mistakes.selectById(id);
        if(mistake==null || mistake.getStudentId()!=user.id()) throw notFound();
        return mistake;
    }
    private TaskQuestion snapshot(long id) {
        return tasks.questionById(id);
    }
    private static MistakeView view(MistakeRow row) {
        return new MistakeView(row.getId().toString(),row.getCourseId().toString(),row.getQuestionId().toString(),
                row.getLastWrongTaskQuestionId().toString(),row.getWrongCount(),
                time(row.getLastWrongAt()),row.getMasteryStatus(),time(row.getMasteredAt()));
    }
    private MistakeView view(Mistake mistake) {
        Long courseId=mistakes.courseIdOfQuestion(mistake.getQuestionId());
        return new MistakeView(mistake.getId().toString(),courseId.toString(),mistake.getQuestionId().toString(),
                mistake.getLastWrongTaskQuestionId().toString(),mistake.getWrongCount(),
                time(mistake.getLastWrongAt()),mistake.getMasteryStatus(),time(mistake.getMasteredAt()));
    }
    private List<Option> options(TaskQuestion q) {return read(q.getOptionsJson(),new TypeReference<List<Option>>(){});}
    private List<String> answer(TaskQuestion q) {return read(q.getCorrectAnswerJson(),new TypeReference<List<String>>(){});}
    private <T>T read(String value,TypeReference<T> type) {
        try {return json.readValue(value,type);}
        catch(JsonProcessingException e) {throw new IllegalStateException("错题 JSON 数据损坏",e);}
    }
    private String write(Object value) {
        try {return json.writeValueAsString(value);}
        catch(JsonProcessingException e) {throw new IllegalStateException(e);}
    }
    private String hash(long snapshotId,List<String> selected) {
        try {
            List<String> normalized=new ArrayList<>(selected==null?List.of():selected);
            normalized.sort(Comparator.nullsFirst(String::compareTo));
            byte[] bytes=json.writeValueAsBytes(Map.of("taskQuestionId",snapshotId,"selectedOptions",normalized));
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch(JsonProcessingException|NoSuchAlgorithmException e) {throw new IllegalStateException(e);}
    }
    private long positive(String raw) {
        try {long id=Long.parseLong(raw); if(id>0)return id;} catch(Exception ignored){}
        throw invalid("快照 ID 不正确");
    }
    private static String time(LocalDateTime value) {
        if(value==null)return null;
        return value.atZone(ZONE).toOffsetDateTime().toString();
    }
    private long offset(int page,int size) {
        if(page<1 || size<1 || size>100) throw invalid("page 至少为 1，size 为 1 到 100");
        return ((long)page-1)*size;
    }
    private void student(LoginUser user) {
        if(user.role()!=UserRole.STUDENT) throw new ApiException(HttpStatus.FORBIDDEN,"ROLE_FORBIDDEN","仅学生可查看本人错题");
    }
    private ApiException invalid(String message) {return new ApiException(HttpStatus.BAD_REQUEST,"INVALID_PRACTICE",message);}
    private ApiException notFound() {return new ApiException(HttpStatus.NOT_FOUND,"MISTAKE_NOT_FOUND","错题不存在或不可访问");}
    private ApiException conflict() {return new ApiException(HttpStatus.CONFLICT,"IDEMPOTENCY_CONFLICT","请求标识已用于其他复练答案");}
}
