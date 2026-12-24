package com.mind.analysis.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** 四种练习共用的答案判分规则。 */
public final class AnswerGrader {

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
            if (!alternative.isBlank() && matchesAlternative(user, normalize(alternative))) return true;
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
        return accepted.stream().map(AnswerGrader::normalize).filter(s -> !s.isEmpty())
                .anyMatch(expected -> matchesAlternative(user, expected));
    }

    public static String referenceAnswer(JsonNode answer) {
        return answer == null ? "" : answer.path("referenceAnswer").asText("");
    }

    private static boolean matchesAlternative(String user, String expected) {
        return user.equals(expected) || (expected.length() >= 2 && user.contains(expected));
    }

    /** 统一空白、标点、全角符号和常见化学下标，减少表达格式造成的误判。 */
    public static String normalize(String value) {
        if (value == null) return "";
        return value.trim().toLowerCase(Locale.ROOT)
                .replaceAll("\\s+", "")
                .replace('（', '(').replace('）', ')')
                .replace('，', ',').replace('。', '.')
                .replace('；', ';').replace('：', ':')
                .replace('＋', '+').replace('－', '-').replace('＝', '=')
                .replace("₀", "0").replace("₁", "1").replace("₂", "2")
                .replace("₃", "3").replace("₄", "4").replace("₅", "5")
                .replace("₆", "6").replace("₇", "7").replace("₈", "8")
                .replace("₉", "9").replace("↑", "").replace("↓", "");
    }
}
