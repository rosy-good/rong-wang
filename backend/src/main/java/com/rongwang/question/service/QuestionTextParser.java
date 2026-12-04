package com.rongwang.question.service;

import com.rongwang.question.dto.QuestionDtos.Option;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 题库批量导入的粘贴文本解析器：把教师从网页 / Word 复制的题目文本解析为结构化题目。
 * 只做格式解析与按题型归一化；分值范围、选项数量等业务校验由 {@link QuestionService} 复用既有校验完成。
 *
 * <p>格式约定（前端导入页有同样说明）：
 * <pre>
 * 【单选】题干文字
 * A. 选项一
 * B. 选项二
 * 答案：A
 * 解析：解析文字（可省略）
 * 分值：2.50（可省略，默认单选/判断 2 分、多选 4 分）
 * </pre>
 * 每道题以【单选】【多选】【判断】（或 单选题/多选题/判断题）标记开头，可带 "1." 序号前缀；
 * 选项出现之前的非格式行视为题干续行；判断题可不写选项（自动生成 A 正确、B 错误），答案写 正确/错误 或 A/B；
 * 多选答案写 AC 或 A、C。题目标记之前的文本行与超过 100 道的部分进入 warnings，不静默吞掉。
 */
public final class QuestionTextParser {

    /** 单次粘贴最多解析的题目数量。 */
    public static final int MAX_QUESTIONS = 100;

    private static final Map<String, String> TYPE_NAMES = Map.of(
            "单选题", "SINGLE", "单选", "SINGLE",
            "多选题", "MULTIPLE", "多选", "MULTIPLE",
            "判断题", "JUDGMENT", "判断", "JUDGMENT");

    private static final Pattern MARKER = Pattern.compile(
            "^\\s*(?:\\d{1,3}\\s*[.、．]\\s*)?【\\s*(单选题|多选题|判断题|单选|多选|判断)\\s*】\\s*(.*)$");
    private static final Pattern OPTION = Pattern.compile("^\\s*([A-Z])\\s*[.、．:：)）]\\s*(.+?)\\s*$");
    private static final Pattern ANSWER = Pattern.compile("^\\s*答案\\s*[:：]\\s*(.*)$");
    private static final Pattern EXPLANATION = Pattern.compile("^\\s*解析\\s*[:：]\\s*(.*)$");
    private static final Pattern SCORE = Pattern.compile("^\\s*(?:分值|分数)\\s*[:：]\\s*(.+?)\\s*$");

    private static final Set<String> JUDGMENT_TRUE = Set.of("正确", "对", "√", "A", "是", "T", "TRUE");
    private static final Set<String> JUDGMENT_FALSE = Set.of("错误", "错", "×", "X", "B", "否", "F", "FALSE");

    public record ParseOutcome(List<ParsedBlock> blocks, List<String> warnings) {}

    /** 解析后的单个题目块：errors 非空表示格式解析失败，此时其余字段仅供参考、不应入库。 */
    public record ParsedBlock(int startLine, String type, String stem, List<Option> options,
                              List<String> answers, BigDecimal score, String explanation,
                              List<String> errors) {}

    public ParseOutcome parse(String text) {
        List<ParsedBlock> blocks = new ArrayList<>();
        List<String> warnings = new ArrayList<>();
        BlockBuilder current = null;
        boolean truncated = false;
        boolean skipping = false;
        int lineNo = 0;
        for (String raw : text == null ? List.<String>of() : text.lines().toList()) {
            lineNo++;
            Matcher marker = MARKER.matcher(raw);
            if (marker.matches()) {
                if (current != null) blocks.add(current.finish());
                current = null;
                if (blocks.size() >= MAX_QUESTIONS) {
                    if (!truncated) {
                        warnings.add("题目超过 " + MAX_QUESTIONS + " 道，仅解析前 " + MAX_QUESTIONS + " 道");
                        truncated = true;
                    }
                    skipping = true;
                } else {
                    skipping = false;
                    current = new BlockBuilder(lineNo, TYPE_NAMES.get(marker.group(1)));
                    appendStem(current, marker.group(2));
                }
                continue;
            }
            if (skipping) continue;
            if (current == null) {
                if (!raw.isBlank()) warnings.add("第 " + lineNo + " 行位于题目标记之前，已忽略：" + raw.trim());
                continue;
            }
            consume(current, raw);
        }
        if (current != null) blocks.add(current.finish());
        return new ParseOutcome(blocks, warnings);
    }

    private static void consume(BlockBuilder block, String raw) {
        if (raw.isBlank()) return;
        Matcher option = OPTION.matcher(raw);
        if (option.matches()) {
            block.markStarted();
            String key = option.group(1);
            String text = option.group(2).trim();
            if (block.options.containsKey(key)) {
                block.errors.add("选项 " + key + " 重复");
                return;
            }
            block.options.put(key, text);
            return;
        }
        Matcher answer = ANSWER.matcher(raw);
        if (answer.matches()) {
            if (block.hasAnswer) {
                block.errors.add("答案行重复");
                return;
            }
            block.hasAnswer = true;
            block.answerRaw = answer.group(1).trim();
            return;
        }
        Matcher explanation = EXPLANATION.matcher(raw);
        if (explanation.matches()) {
            if (block.hasExplanation) {
                block.errors.add("解析行重复");
                return;
            }
            block.hasExplanation = true;
            block.explanation = explanation.group(1).trim();
            return;
        }
        Matcher score = SCORE.matcher(raw);
        if (score.matches()) {
            if (block.hasScore) {
                block.errors.add("分值行重复");
                return;
            }
            block.hasScore = true;
            try {
                block.score = new BigDecimal(score.group(1).trim());
            } catch (NumberFormatException exception) {
                block.errors.add("分值格式不正确：" + score.group(1).trim());
            }
            return;
        }
        if (!block.contentStarted()) {
            appendStem(block, raw);
            return;
        }
        block.errors.add("无法识别的行：" + raw.trim());
    }

    private static void appendStem(BlockBuilder block, String text) {
        String trimmed = text.trim();
        if (trimmed.isEmpty()) return;
        if (block.stem.length() > 0) block.stem.append('\n');
        block.stem.append(trimmed);
    }

    private static final class BlockBuilder {
        private final int startLine;
        private final String type;
        private final StringBuilder stem = new StringBuilder();
        private final Map<String, String> options = new LinkedHashMap<>();
        private final List<String> errors = new ArrayList<>();
        private String answerRaw;
        private String explanation;
        private BigDecimal score;
        private boolean hasAnswer;
        private boolean hasExplanation;
        private boolean hasScore;
        private boolean started;

        BlockBuilder(int startLine, String type) {
            this.startLine = startLine;
            this.type = type;
        }

        void markStarted() {
            started = true;
        }

        boolean contentStarted() {
            return started;
        }

        ParsedBlock finish() {
            List<String> answers = parseAnswers();
            List<Option> optionList = options.isEmpty() && "JUDGMENT".equals(type)
                    ? List.of(new Option("A", "正确"), new Option("B", "错误"))
                    : options.entrySet().stream().map(e -> new Option(e.getKey(), e.getValue())).toList();
            return new ParsedBlock(startLine, type, stem.toString().trim(), optionList, answers,
                    score != null ? score : defaultScore(), explanation, errors);
        }

        private BigDecimal defaultScore() {
            return "MULTIPLE".equals(type) ? new BigDecimal("4.00") : new BigDecimal("2.00");
        }

        private List<String> parseAnswers() {
            if (!hasAnswer) {
                errors.add("缺少答案行（如：答案：A 或 答案：AC）");
                return null;
            }
            if (answerRaw == null || answerRaw.isBlank()) {
                errors.add("答案不能为空");
                return null;
            }
            if ("JUDGMENT".equals(type)) {
                String normalized = answerRaw.toUpperCase(Locale.ROOT);
                if (JUDGMENT_TRUE.contains(normalized)) return List.of("A");
                if (JUDGMENT_FALSE.contains(normalized)) return List.of("B");
                errors.add("判断题答案应为 正确/错误 或 A/B：" + answerRaw);
                return null;
            }
            String compact = answerRaw.replaceAll("\\s+", "");
            List<String> tokens;
            if (compact.matches("[A-Z]+")) {
                tokens = compact.chars().mapToObj(c -> String.valueOf((char) c)).toList();
            } else if (compact.contains("、") || compact.contains("，") || compact.contains(",")) {
                tokens = new ArrayList<>(List.of(compact.split("[、，,]")));
            } else {
                errors.add("答案格式无法识别（请使用 A、AC 或 A、C）：" + answerRaw);
                return null;
            }
            List<String> keys = new ArrayList<>();
            Set<String> seen = new HashSet<>();
            for (String token : tokens) {
                if (!token.matches("[A-Z]")) {
                    errors.add("答案包含无法识别的选项：" + token);
                    continue;
                }
                if (!seen.add(token)) {
                    errors.add("答案包含重复选项：" + token);
                    continue;
                }
                keys.add(token);
            }
            if (keys.isEmpty()) errors.add("答案格式无法识别（请使用 A、AC 或 A、C）：" + answerRaw);
            return keys;
        }
    }
}
