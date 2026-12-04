package com.rongwang.question.dto;

import com.rongwang.question.dto.QuestionDtos.Option;
import com.rongwang.question.dto.QuestionDtos.WriteRequest;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

public final class ImportDtos {
    private ImportDtos() {}

    /** 粘贴文本解析预览请求。 */
    public record PreviewRequest(
            @NotBlank(message = "请粘贴题目文本")
            @Size(max = 100000, message = "题目文本最多 100000 字符") String text) {}

    /** 批量保存请求：复用逐题新增的 WriteRequest，后端逐条复用同一套校验。 */
    public record ImportRequest(
            @NotEmpty(message = "题目列表不能为空")
            @Size(max = 100, message = "一次最多导入 100 道题") List<WriteRequest> items) {}

    /** 预览中的一道题：question 为空表示解析或校验失败，错误在 errors 中；index 从 1 开始。 */
    public record PreviewItem(int index, PreviewQuestion question, List<String> errors) {}

    /** 预览中的题目内容（无 id/courseId，尚未入库）。 */
    public record PreviewQuestion(String type, String stem, List<Option> options,
                                  List<String> correctAnswer, String score, String explanation) {}

    public record ImportPreview(List<PreviewItem> items, List<String> warnings) {}

    public record ImportResult(int created) {}
}
