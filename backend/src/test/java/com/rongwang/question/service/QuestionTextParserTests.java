package com.rongwang.question.service;

import com.rongwang.question.dto.QuestionDtos.Option;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class QuestionTextParserTests {

    private final QuestionTextParser parser = new QuestionTextParser();

    @Test
    void parsesSingleChoiceWithAllFields() {
        String text = """
                【单选】Java 语言中，以下哪个是基本数据类型？
                A. int
                B. String
                C. Integer
                答案：A
                解析：String 与 Integer 是引用类型。
                分值：2.50
                """;
        QuestionTextParser.ParseOutcome outcome = parser.parse(text);
        assertThat(outcome.warnings()).isEmpty();
        assertThat(outcome.blocks()).hasSize(1);
        QuestionTextParser.ParsedBlock block = outcome.blocks().get(0);
        assertThat(block.type()).isEqualTo("SINGLE");
        assertThat(block.stem()).isEqualTo("Java 语言中，以下哪个是基本数据类型？");
        assertThat(block.options()).containsExactly(
                new Option("A", "int"), new Option("B", "String"), new Option("C", "Integer"));
        assertThat(block.answers()).containsExactly("A");
        assertThat(block.score()).isEqualByComparingTo("2.50");
        assertThat(block.explanation()).isEqualTo("String 与 Integer 是引用类型。");
        assertThat(block.errors()).isEmpty();
    }

    @Test
    void parsesMultipleChoiceWithCompactAndSeparatedAnswers() {
        for (String answer : List.of("答案：AC", "答案：A、C", "答案：A，C", "答案：A,C")) {
            QuestionTextParser.ParsedBlock block = parser.parse("""
                    【多选】以下哪些属于关系型数据库？
                    A. MySQL
                    B. Redis
                    C. PostgreSQL
                    %s
                    """.formatted(answer)).blocks().get(0);
            assertThat(block.answers()).containsExactly("A", "C");
        }
    }

    @Test
    void parsesJudgmentWithTextAndLetterAnswersAndAutoOptions() {
        QuestionTextParser.ParsedBlock correct = parser.parse("""
                【判断】HTTP 是无状态协议。
                答案：正确
                """).blocks().get(0);
        assertThat(correct.type()).isEqualTo("JUDGMENT");
        assertThat(correct.options()).containsExactly(new Option("A", "正确"), new Option("B", "错误"));
        assertThat(correct.answers()).containsExactly("A");

        QuestionTextParser.ParsedBlock wrong = parser.parse("【判断】HTTPS 是协议。\n答案：B").blocks().get(0);
        assertThat(wrong.answers()).containsExactly("B");
    }

    @Test
    void fillsDefaultScoresByType() {
        assertThat(parser.parse("【单选】题干\nA. x\nB. y\n答案：A").blocks().get(0).score())
                .isEqualByComparingTo("2.00");
        assertThat(parser.parse("【判断】题干\n答案：对").blocks().get(0).score())
                .isEqualByComparingTo("2.00");
        assertThat(parser.parse("【多选】题干\nA. x\nB. y\n答案：AB").blocks().get(0).score())
                .isEqualByComparingTo("4.00");
    }

    @Test
    void appendsStemContinuationLinesBeforeOptions() {
        QuestionTextParser.ParsedBlock block = parser.parse("""
                【单选】
                题干第一行
                题干第二行
                A. 选项一
                B. 选项二
                答案：A
                """).blocks().get(0);
        assertThat(block.stem()).isEqualTo("题干第一行\n题干第二行");
    }

    @Test
    void acceptsNumberingPrefixAndVariousOptionSeparators() {
        QuestionTextParser.ParsedBlock block = parser.parse("""
                1.【单选题】带序号的题干
                A、选项一
                B．选项二
                C) 选项三
                D：选项四
                答案：D
                """).blocks().get(0);
        assertThat(block.type()).isEqualTo("SINGLE");
        assertThat(block.options()).hasSize(4);
        assertThat(block.answers()).containsExactly("D");
    }

    @Test
    void ignoresLinesBeforeFirstMarkerWithWarning() {
        QuestionTextParser.ParseOutcome outcome = parser.parse("""
                说明文字
                【单选】题干
                A. x
                B. y
                答案：A
                """);
        assertThat(outcome.blocks()).hasSize(1);
        assertThat(outcome.warnings()).containsExactly("第 1 行位于题目标记之前，已忽略：说明文字");
    }

    @Test
    void truncatesBeyondMaxWithSingleWarning() {
        StringBuilder text = new StringBuilder();
        for (int i = 1; i <= 101; i++) {
            text.append("【判断】第").append(i).append("题\n答案：正确\n\n");
        }
        QuestionTextParser.ParseOutcome outcome = parser.parse(text.toString());
        assertThat(outcome.blocks()).hasSize(100);
        assertThat(outcome.warnings()).containsExactly("题目超过 100 道，仅解析前 100 道");
    }

    @Test
    void parsesMultipleBlocksSeparatedByBlankLines() {
        QuestionTextParser.ParseOutcome outcome = parser.parse("""
                【单选】第一题
                A. x
                B. y
                答案：A

                【多选】第二题
                A. x
                B. y
                答案：AB
                """);
        assertThat(outcome.blocks()).hasSize(2);
        assertThat(outcome.blocks().get(0).type()).isEqualTo("SINGLE");
        assertThat(outcome.blocks().get(1).type()).isEqualTo("MULTIPLE");
        assertThat(outcome.blocks().get(1).startLine()).isEqualTo(6);
    }

    @Test
    void reportsDuplicateAnswerAndOptionLines() {
        QuestionTextParser.ParsedBlock block = parser.parse("""
                【单选】题干
                A. x
                A. y
                答案：A
                答案：B
                """).blocks().get(0);
        assertThat(block.errors()).containsExactly("选项 A 重复", "答案行重复");
    }

    @Test
    void reportsUnrecognizedLineAfterOptionsStarted() {
        QuestionTextParser.ParsedBlock block = parser.parse("""
                【单选】题干
                A. x
                B. y
                这是答案 A 的补充说明
                """).blocks().get(0);
        assertThat(block.errors()).containsExactly("无法识别的行：这是答案 A 的补充说明",
                "缺少答案行（如：答案：A 或 答案：AC）");
    }

    @Test
    void reportsMissingAnswerAndInvalidScoreAndInvalidJudgmentAnswer() {
        assertThat(parser.parse("【单选】题干\nA. x\nB. y").blocks().get(0).errors())
                .containsExactly("缺少答案行（如：答案：A 或 答案：AC）");
        assertThat(parser.parse("【单选】题干\nA. x\nB. y\n答案：A\n分值：abc").blocks().get(0).errors())
                .containsExactly("分值格式不正确：abc");
        assertThat(parser.parse("【判断】题干\n答案：可能").blocks().get(0).errors())
                .containsExactly("判断题答案应为 正确/错误 或 A/B：可能");
        assertThat(parser.parse("【单选】题干\nA. x\nB. y\n答案：1B").blocks().get(0).errors())
                .containsExactly("答案格式无法识别（请使用 A、AC 或 A、C）：1B");
    }

    @Test
    void reportsDuplicateAnswerKeysAndEmptyAnswer() {
        assertThat(parser.parse("【多选】题干\nA. x\nB. y\n答案：AA").blocks().get(0).errors())
                .containsExactly("答案包含重复选项：A");
        assertThat(parser.parse("【单选】题干\nA. x\nB. y\n答案：").blocks().get(0).errors())
                .containsExactly("答案不能为空");
    }

    @Test
    void emptyAndBlankTextProduceNoBlocks() {
        assertThat(parser.parse("").blocks()).isEmpty();
        assertThat(parser.parse("   \n  \n").blocks()).isEmpty();
        assertThat(parser.parse(null).blocks()).isEmpty();
    }
}
