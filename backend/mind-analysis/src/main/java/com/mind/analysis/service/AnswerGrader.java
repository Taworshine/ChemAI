package com.mind.analysis.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 四种练习共用的答案判分规则。 */
public final class AnswerGrader {

    private static final Pattern CHOICE_PATTERN = Pattern.compile(
            "^\\s*(?:(?:答案|选项|选)(?:是|为)?)?\\s*[:：]?\\s*([A-Za-z])(?=\\s*$|[\\s.．。、,，:：;；)）\\]】])");

    private AnswerGrader() {
    }

    /** 普通练习兼容旧的纯文本答案和新的结构化答案。 */
    public static boolean matchesNormal(String userAnswer, String storedAnswer, ObjectMapper objectMapper) {
        if (storedAnswer == null) return false;
        String trimmed = storedAnswer.trim();
        if (trimmed.startsWith("{")) {
            try {
                JsonNode node = objectMapper.readTree(trimmed);
                if (node != null && node.isObject()) return matches(userAnswer, node);
            } catch (Exception ignored) {
                // 旧数据即使恰好以 { 开头，也仍按普通文本答案判分。
            }
        }
        String user = normalize(userAnswer);
        if (user.isEmpty()) return false;
        // 教师旧数据可用换行或 || 提供多个等价答案。
        for (String alternative : trimmed.split("\\R|\\|\\|")) {
            if (!alternative.isBlank() && matchesUserAnswer(userAnswer, alternative)) return true;
        }
        return false;
    }

    /** 结构化答案：必答关键词优先；否则匹配参考答案及可接受答案。 */
    public static boolean matches(String userAnswer, JsonNode answer) {
        String user = normalize(userAnswer);
        if (user.isEmpty() || answer == null || !answer.isObject()) return false;
        JsonNode required = answer.path("required");
        if (required.isArray() && required.size() > 0) {
            for (JsonNode group : required) {
                List<String> choices = new ArrayList<>();
                if (group.isArray()) group.forEach(choice -> choices.add(choice.asText()));
                else choices.add(group.asText());
                boolean found = choices.stream().map(AnswerGrader::normalize)
                        .filter(s -> !s.isEmpty()).anyMatch(user::contains);
                if (!found) return false;
            }
            return true;
        }
        List<String> accepted = new ArrayList<>();
        if (answer.path("referenceAnswer").isTextual()) accepted.add(answer.path("referenceAnswer").asText());
        JsonNode alternatives = answer.path("accepted");
        if (alternatives.isArray()) alternatives.forEach(item -> accepted.add(item.asText()));
        return accepted.stream().filter(s -> s != null && !s.isBlank())
                .anyMatch(expected -> matchesUserAnswer(userAnswer, expected));
    }

    public static String referenceAnswer(JsonNode answer) {
        return answer == null ? "" : answer.path("referenceAnswer").asText("");
    }

    private static boolean matchesUserAnswer(String userAnswer, String expectedAnswer) {
        String userChoice = choiceKey(userAnswer);
        String expectedChoice = choiceKey(expectedAnswer);
        if (expectedChoice != null) return expectedChoice.equals(userChoice);
        return matchesAlternative(normalize(userAnswer), normalize(expectedAnswer));
    }

    private static boolean matchesAlternative(String user, String expected) {
        if (user.equals(expected) || canonicalEquation(user).equals(canonicalEquation(expected))) return true;
        if (expected.length() >= 2 && user.contains(expected)) return true;
        // “氢气（H2）”等参考答案允许学生只写括号外的文字结论。
        String expectedMain = expected.replaceAll("\\([^()]*\\)", "");
        return expectedMain.length() >= 2
                && (user.equals(expectedMain) || canonicalEquation(user).equals(canonicalEquation(expectedMain)));
    }

    /** 提取选择题选项，兼容 B、B。解析、答案：B 等写法，避免把普通英文单词当选项。 */
    private static String choiceKey(String value) {
        if (value == null) return null;
        Matcher matcher = CHOICE_PATTERN.matcher(value);
        return matcher.find() ? matcher.group(1).toLowerCase(Locale.ROOT) : null;
    }

    /** 化学方程式允许反应物或生成物的书写顺序不同，但保留化学计量数；离子方程式仍以精确匹配为主。 */
    private static String canonicalEquation(String normalized) {
        if (normalized.indexOf('=') < 0) return normalized;
        String[] sides = normalized.split("=", -1);
        if (sides.length != 2) return normalized;
        return canonicalSide(sides[0]) + "=" + canonicalSide(sides[1]);
    }

    private static String canonicalSide(String side) {
        if (!side.contains("+")) return side;
        String[] terms = side.split("\\+", -1);
        for (String term : terms) if (term.isEmpty()) return side;
        Arrays.sort(terms);
        return String.join("+", terms);
    }

    /** 统一空白、标点、全角符号、化学上下标和方程式箭头，减少表达格式造成的误判。 */
    public static String normalize(String value) {
        if (value == null) return "";
        return value.trim().toLowerCase(Locale.ROOT)
                .replaceAll("\\s+", "")
                .replace('（', '(').replace('）', ')')
                .replace('，', ',').replace('。', '.').replace('．', '.')
                .replace('；', ';').replace('：', ':')
                .replace('＋', '+').replace('－', '-').replace('＝', '=')
                .replace("₀", "0").replace("₁", "1").replace("₂", "2")
                .replace("₃", "3").replace("₄", "4").replace("₅", "5")
                .replace("₆", "6").replace("₇", "7").replace("₈", "8")
                .replace("₉", "9")
                .replace("⁰", "0").replace("¹", "1").replace("²", "2")
                .replace("³", "3").replace("⁴", "4").replace("⁵", "5")
                .replace("⁶", "6").replace("⁷", "7").replace("⁸", "8")
                .replace("⁹", "9").replace("⁺", "+").replace("⁻", "-")
                .replace("→", "=").replace("⟶", "=").replace("⇌", "=")
                .replace("↑", "").replace("↓", "")
                .replaceFirst("^(答案|正确答案|参考答案):", "");
    }
}
