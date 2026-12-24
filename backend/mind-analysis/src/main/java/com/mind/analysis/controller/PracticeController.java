package com.mind.analysis.controller;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mind.analysis.entity.PracticeRecord;
import com.mind.analysis.mapper.PracticeRecordMapper;
import com.mind.analysis.service.AnswerGrader;
import com.mind.common.Result;
import com.mind.knowledge.entity.QuestionBank;
import com.mind.knowledge.mapper.QuestionBankMapper;
import org.springframework.web.bind.annotation.*;

import java.util.*;
import java.util.stream.Collectors;

/** 在线练习：四种模式均由后端判分并复用 practice_record 归档。 */
@RestController
@RequestMapping("/api/practice")
public class PracticeController {

    private static final Set<String> UNIFIED_MODES = Set.of("QUICK", "COMPOSITE", "LINKED");
    private final QuestionBankMapper questionBankMapper;
    private final PracticeRecordMapper practiceRecordMapper;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public PracticeController(QuestionBankMapper questionBankMapper, PracticeRecordMapper practiceRecordMapper) {
        this.questionBankMapper = questionBankMapper;
        this.practiceRecordMapper = practiceRecordMapper;
    }

    /** 随机抽题（不返回答案）。 */
    @GetMapping("/questions")
    public Result<List<Map<String, Object>>> questions(@RequestParam String subject,
                                                       @RequestParam(defaultValue = "5") int count,
                                                       @RequestParam(required = false) Long questionId) {
        QueryWrapper<QuestionBank> query = new QueryWrapper<QuestionBank>()
                .eq("subject", subject)
                .notLikeRight("question_type", "综合大题")
                .notLikeRight("question_type", "关联填空")
                .notLikeRight("question_type", "快速练习")
                .notLikeRight("question_type", "普通练习_");
        if (questionId != null) query.eq("id", questionId);
        List<QuestionBank> all = questionBankMapper.selectList(query);
        if (questionId == null) Collections.shuffle(all);
        List<Map<String, Object>> result = all.stream().limit(Math.max(1, Math.min(count, 30))).map(q -> {
            Map<String, Object> m = new HashMap<>();
            m.put("id", q.getId());
            m.put("subject", q.getSubject());
            m.put("conceptName", q.getConceptName());
            m.put("questionType", q.getQuestionType());
            m.put("content", q.getContent());
            m.put("difficulty", q.getDifficulty());
            return m;
        }).collect(Collectors.toList());
        return Result.ok(result);
    }

    /** 普通练习：兼容旧文本答案，同时支持可接受答案和必答关键词。 */
    @PostMapping("/submit")
    public Result<Map<String, Object>> submit(@RequestBody Map<String, Object> body) throws Exception {
        Long studentId = StpUtil.getLoginIdAsLong();
        String subject = String.valueOf(body.getOrDefault("subject", ""));
        List<Map<String, Object>> answers = answersOf(body);
        int correct = 0;
        List<Map<String, Object>> details = new ArrayList<>();
        for (Map<String, Object> a : answers) {
            Long qid = Long.valueOf(String.valueOf(a.get("questionId")));
            String userAnswer = text(a.get("userAnswer"));
            QuestionBank q = questionBankMapper.selectById(qid);
            if (q == null || !Objects.equals(q.getSubject(), subject)) continue;
            boolean right = AnswerGrader.matchesNormal(userAnswer, q.getAnswer(), objectMapper);
            if (right) correct++;
            details.add(baseDetail(qid, null, q.getContent(), userAnswer,
                    referenceOf(q.getAnswer()), imageOf(q.getAnswer()), right, q, "NORMAL"));
        }
        if (details.isEmpty()) throw new IllegalArgumentException("没有可提交的有效题目");
        return Result.ok(saveRecord(studentId, subject, correct, details));
    }

    /**
     * 快速练习、综合大题、关联填空提交。答案以题库中的已发布版本为准，
     * 不信任浏览器上传的正确标记，也不需要新增数据库字段。
     */
    @PostMapping("/submit-unified")
    public Result<Map<String, Object>> submitUnified(@RequestBody Map<String, Object> body) throws Exception {
        Long studentId = StpUtil.getLoginIdAsLong();
        String mode = text(body.get("mode")).toUpperCase(Locale.ROOT);
        if (!UNIFIED_MODES.contains(mode)) throw new IllegalArgumentException("练习模式不正确");
        String publicId = text(body.get("questionId"));
        String numericId = publicId.startsWith("db-") ? publicId.substring(3) : publicId;
        Long id;
        try {
            id = Long.valueOf(numericId);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("题目编号不正确");
        }
        QuestionBank question = questionBankMapper.selectById(id);
        if (question == null || !publishedType(mode).equals(question.getQuestionType())) {
            throw new IllegalArgumentException("题目不存在、未发布或已停用");
        }
        String subject = text(body.get("subject"));
        if (!Objects.equals(question.getSubject(), subject)) throw new IllegalArgumentException("题目学科不一致");
        JsonNode content = readObject(question.getContent());
        JsonNode answerRoot = readObject(question.getAnswer());
        Map<String, JsonNode> prompts = new LinkedHashMap<>();
        Map<String, JsonNode> expectedAnswers = new LinkedHashMap<>();
        if ("QUICK".equals(mode)) {
            prompts.put("main", content.path("title"));
            expectedAnswers.put("main", answerRoot);
        } else {
            String collection = "LINKED".equals(mode) ? "blanks" : "questions";
            String title = "LINKED".equals(mode) ? "label" : "title";
            for (JsonNode item : content.path(collection)) {
                String itemId = item.path("id").asText();
                prompts.put(itemId, item.path(title));
                expectedAnswers.put(itemId, answerRoot.path(itemId));
            }
        }

        List<Map<String, Object>> answers = answersOf(body);
        if (answers.size() > 30) throw new IllegalArgumentException("单次最多提交 30 项答案");
        int correct = 0;
        List<Map<String, Object>> details = new ArrayList<>();
        Set<String> submitted = new HashSet<>();
        for (Map<String, Object> answer : answers) {
            String itemId = text(answer.get("itemId"));
            if (itemId.isEmpty()) itemId = "main";
            if (!prompts.containsKey(itemId) || !submitted.add(itemId)) {
                throw new IllegalArgumentException("小问编号不正确或重复提交：" + itemId);
            }
            String userAnswer = text(answer.get("userAnswer"));
            JsonNode expected = expectedAnswers.get(itemId);
            boolean right = AnswerGrader.matches(userAnswer, expected);
            if (right) correct++;
            Map<String, Object> detail = baseDetail(publicId, itemId, prompts.get(itemId).asText(),
                    userAnswer, AnswerGrader.referenceAnswer(expected), expected.path("answerImage").asText(""),
                    right, question, mode);
            details.add(detail);
        }
        return Result.ok(saveRecord(studentId, subject, correct, details));
    }

    /** 我的练习记录（学生端）。 */
    @GetMapping("/records")
    public Result<List<PracticeRecord>> records() {
        return Result.ok(practiceRecordMapper.selectList(
                new QueryWrapper<PracticeRecord>().eq("student_id", StpUtil.getLoginIdAsLong())
                        .orderByDesc("id")));
    }

    /** 练习统计：真实总次数 + 各学科加权平均分 + 最近 8 条。 */
    @GetMapping("/stats")
    public Result<Map<String, Object>> stats() {
        List<PracticeRecord> all = practiceRecordMapper.selectList(new QueryWrapper<>());
        Map<String, List<PracticeRecord>> bySubject = all.stream()
                .filter(r -> r.getTotal() != null && r.getTotal() > 0)
                .collect(Collectors.groupingBy(PracticeRecord::getSubject));
        Map<String, Object> data = new HashMap<>();
        data.put("total", all.size());
        data.put("bySubject", bySubject.entrySet().stream().map(e -> {
            int total = e.getValue().stream().mapToInt(PracticeRecord::getTotal).sum();
            int score = e.getValue().stream().mapToInt(PracticeRecord::getScore).sum();
            Map<String, Object> m = new HashMap<>();
            m.put("subject", e.getKey());
            m.put("avg", total == 0 ? 0 : Math.round(score * 100.0 / total));
            m.put("count", e.getValue().size());
            return m;
        }).collect(Collectors.toList()));
        data.put("recent", all.stream().sorted(Comparator.comparing(PracticeRecord::getId).reversed())
                .limit(8).collect(Collectors.toList()));
        return Result.ok(data);
    }

    private Map<String, Object> saveRecord(Long studentId, String subject, int correct,
                                           List<Map<String, Object>> details) throws Exception {
        PracticeRecord record = new PracticeRecord();
        record.setStudentId(studentId);
        record.setSubject(subject);
        record.setScore(correct);
        record.setTotal(details.size());
        record.setDetail(objectMapper.writeValueAsString(details));
        practiceRecordMapper.insert(record);
        Map<String, Object> data = new HashMap<>();
        data.put("recordId", record.getId());
        data.put("score", correct);
        data.put("total", details.size());
        data.put("details", details);
        return data;
    }

    private Map<String, Object> baseDetail(Object questionId, String itemId, String content,
                                           String userAnswer, String rightAnswer, String answerImage, boolean correct,
                                           QuestionBank question, String mode) {
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("questionId", questionId);
        if (itemId != null) detail.put("itemId", itemId);
        detail.put("content", content);
        detail.put("userAnswer", userAnswer);
        detail.put("rightAnswer", rightAnswer);
        detail.put("answerImage", answerImage);
        detail.put("correct", correct);
        detail.put("conceptName", question.getConceptName());
        detail.put("subject", question.getSubject());
        detail.put("mode", mode);
        return detail;
    }

    private String referenceOf(String storedAnswer) {
        if (storedAnswer == null) return "";
        try {
            JsonNode node = objectMapper.readTree(storedAnswer);
            if (node.isObject()) return AnswerGrader.referenceAnswer(node);
        } catch (Exception ignored) {
            // 普通文本答案直接返回。
        }
        return storedAnswer;
    }

    private String imageOf(String storedAnswer) {
        if (storedAnswer == null || !storedAnswer.trim().startsWith("{")) return "";
        try {
            JsonNode node = objectMapper.readTree(storedAnswer);
            return node.isObject() ? node.path("answerImage").asText("") : "";
        } catch (Exception ignored) {
            return "";
        }
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> answersOf(Map<String, Object> body) {
        Object value = body.get("answers");
        if (!(value instanceof List<?>) || ((List<?>) value).isEmpty()) {
            throw new IllegalArgumentException("请至少提交一项答案");
        }
        return (List<Map<String, Object>>) value;
    }

    private JsonNode readObject(String value) throws Exception {
        JsonNode node = objectMapper.readTree(value);
        if (node == null || !node.isObject()) throw new IllegalStateException("题目数据格式损坏");
        return node;
    }

    private String publishedType(String mode) {
        return switch (mode) {
            case "QUICK" -> "快速练习";
            case "COMPOSITE" -> "综合大题";
            case "LINKED" -> "关联填空";
            default -> throw new IllegalArgumentException("练习模式不正确");
        };
    }

    private static String text(Object value) {
        return value == null ? "" : String.valueOf(value).trim();
    }
}
