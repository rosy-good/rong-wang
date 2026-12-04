package com.rongwang.question.service;

import com.rongwang.ai.AiChatClient;
import com.rongwang.auth.session.LoginUser;
import com.rongwang.common.exception.ApiException;
import com.rongwang.config.AiProperties;
import com.rongwang.question.dto.AiGenerateRequest;
import com.rongwang.question.dto.ImportDtos.ImportPreview;
import com.rongwang.question.dto.ImportDtos.PreviewRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/** AI 智能出题：大模型生成题目文本，复用批量导入的解析/校验链返回预览，不写库。 */
@Service
public class AiQuestionService {

    private static final String SYSTEM_PROMPT = """
            你是一名课程题库出题助手。请严格按照下面的文本格式输出题目，每道题之间空一行。
            不要输出任何格式以外的说明、问候、标题、编号或代码块标记。

            【单选】题干内容
            A. 选项一
            B. 选项二
            C. 选项三
            D. 选项四
            答案：A
            解析：解析文字
            分值：2

            【多选】题干内容
            A. 选项一
            B. 选项二
            C. 选项三
            D. 选项四
            答案：A、C
            解析：解析文字
            分值：4

            【判断】题干内容
            答案：正确
            解析：解析文字
            分值：2

            规则：
            1. 题目标记只能使用【单选】【多选】【判断】三种，标记后直接写题干。
            2. 单选和判断题有且只有一个正确答案；多选至少两个正确答案，答案写为 A、C 形式。
            3. 判断题不要输出选项行，答案只写 正确 或 错误。
            4. 每道题必须有 答案： 行；解析： 行可以省略；分值： 行只在用户指定分值时输出。
            5. 选项标识必须用大写字母 A 到 Z，选项与答案一一对应，不得出现答案中不存在的选项。
            6. 只输出题目本身，不要输出任何解释、总结或补充说明。""";

    private final AiChatClient chatClient;
    private final AiProperties properties;
    private final QuestionService questions;

    public AiQuestionService(AiChatClient chatClient, AiProperties properties, QuestionService questions) {
        this.chatClient = chatClient;
        this.properties = properties;
        this.questions = questions;
    }

    public ImportPreview generate(LoginUser user, long courseId, AiGenerateRequest body) {
        if (properties.apiKey() == null || properties.apiKey().isBlank()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "AI_NOT_CONFIGURED",
                    "未配置 AI 密钥（RONGWANG_AI_API_KEY），请先配置后再使用 AI 出题");
        }
        String text = chatClient.complete(SYSTEM_PROMPT, buildUserPrompt(body));
        if (text == null || text.isBlank()) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "AI_EMPTY_RESPONSE", "AI 未生成任何题目，请调整主题后重试");
        }
        // 复用批量导入的解析、校验与课程归属检查：AI 只负责生成题目文本，不写库。
        return questions.preview(user, courseId, new PreviewRequest(text));
    }

    private String buildUserPrompt(AiGenerateRequest body) {
        StringBuilder prompt = new StringBuilder();
        prompt.append("请围绕以下主题出题。\n");
        prompt.append("主题：").append(body.topic().trim()).append('\n');
        prompt.append("题型：").append(typeName(body.type())).append('\n');
        prompt.append("题目数量：").append(body.count() == null ? 5 : body.count()).append(" 道\n");
        if (body.difficulty() != null && !body.difficulty().isBlank()) {
            prompt.append("难度：").append(difficultyName(body.difficulty())).append('\n');
        }
        if (body.score() != null) {
            prompt.append("分值：每道题分值固定为 ").append(body.score().stripTrailingZeros().toPlainString())
                    .append(" 分，输出 分值： 行\n");
        }
        return prompt.toString();
    }

    private String typeName(String type) {
        return switch (type) {
            case "MULTIPLE" -> "多选";
            case "JUDGMENT" -> "判断";
            default -> "单选";
        };
    }

    private String difficultyName(String difficulty) {
        return switch (difficulty) {
            case "EASY" -> "简单";
            case "HARD" -> "较难";
            default -> "中等";
        };
    }
}
