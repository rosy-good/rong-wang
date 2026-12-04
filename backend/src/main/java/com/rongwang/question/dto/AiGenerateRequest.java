package com.rongwang.question.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/** AI 智能出题请求：主题与题型必填，数量缺省 5，难度与分值可选。 */
public record AiGenerateRequest(
        @NotBlank(message = "请填写出题主题")
        @Size(max = 500, message = "出题主题最多 500 字符")
        String topic,

        @NotBlank(message = "请选择题型")
        @Pattern(regexp = "SINGLE|MULTIPLE|JUDGMENT", message = "题型仅支持 SINGLE、MULTIPLE 或 JUDGMENT")
        String type,

        @Min(value = 1, message = "题目数量至少 1 道")
        @Max(value = 20, message = "一次最多生成 20 道题")
        Integer count,

        @Pattern(regexp = "EASY|MEDIUM|HARD", message = "难度仅支持 EASY、MEDIUM 或 HARD")
        String difficulty,

        @Digits(integer = 6, fraction = 2, message = "分值最多两位小数")
        @DecimalMin(value = "0.01", message = "分值必须大于 0")
        @DecimalMax(value = "999999.99", message = "分值不能超过 999999.99")
        BigDecimal score) {
}
