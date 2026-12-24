package com.mind.knowledge.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.mind.common.Result;
import com.mind.knowledge.entity.QuestionBank;
import com.mind.knowledge.mapper.QuestionBankMapper;
import com.mind.system.entity.SysUser;
import com.mind.system.service.SubjectContext;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.*;

/**
 * 综合大题：复用 question_bank 的 content / answer 存储结构化题组，不改变数据库结构。
 * question_type 同时承担题型与状态：综合大题_草稿、综合大题、综合大题_停用。
 */
@RestController
@RequestMapping("/api/composite")
public class CompositeQuestionController {

    public static final String TYPE_DRAFT = "综合大题_草稿";
    public static final String TYPE_PUBLISHED = "综合大题";
    public static final String TYPE_DISABLED = "综合大题_停用";
    private static final List<String> COMPOSITE_TYPES = List.of(TYPE_DRAFT, TYPE_PUBLISHED, TYPE_DISABLED);
    private static final Set<String> DIFFICULTIES = Set.of("易", "中", "难");

    private final QuestionBankMapper questionBankMapper;
    private final SubjectContext subjectContext;
    private final ObjectMapper objectMapper;

    public CompositeQuestionController(QuestionBankMapper questionBankMapper,
                                       SubjectContext subjectContext,
                                       ObjectMapper objectMapper) {
        this.questionBankMapper = questionBankMapper;
        this.subjectContext = subjectContext;
        this.objectMapper = objectMapper;
    }

    /** 教师管理列表，仅返回摘要，避免列表加载全部答案。 */
    @GetMapping("/manage")
    public Result<List<Map<String, Object>>> manageList() {
        SysUser teacher = requireTeacher();
        List<QuestionBank> rows = questionBankMapper.selectList(new QueryWrapper<QuestionBank>()
                .eq("subject", teacher.getSubject())
                .in("question_type", COMPOSITE_TYPES)
                .orderByDesc("id"));
        List<Map<String, Object>> result = new ArrayList<>();
        for (QuestionBank row : rows) result.add(toSummary(row));
        return Result.ok(result);
    }

    /** 教师编辑时读取完整题目与答案。 */
    @GetMapping("/manage/{id}")
    public Result<Map<String, Object>> manageDetail(@PathVariable Long id) {
        return Result.ok(toManageDetail(requireOwnedComposite(id, requireTeacher())));
    }

    /** 新建综合题，一律先保存为草稿。 */
    @PostMapping("/manage")
    public Result<Map<String, Object>> create(@RequestBody Map<String, Object> body) {
        SysUser teacher = requireTeacher();
        QuestionBank question = validatedQuestion(body, teacher.getSubject());
        question.setQuestionType(TYPE_DRAFT);
        question.setCreateTime(LocalDateTime.now());
        questionBankMapper.insert(question);
        return Result.ok(toManageDetail(question));
    }

    /** 更新题组内容，保留原发布状态和创建时间。 */
    @PutMapping("/manage/{id}")
    public Result<Map<String, Object>> update(@PathVariable Long id,
                                              @RequestBody Map<String, Object> body) {
        SysUser teacher = requireTeacher();
        QuestionBank existing = requireOwnedComposite(id, teacher);
        QuestionBank question = validatedQuestion(body, teacher.getSubject());
        question.setId(id);
        question.setQuestionType(existing.getQuestionType());
        question.setCreateTime(existing.getCreateTime());
        questionBankMapper.updateById(question);
        return Result.ok(toManageDetail(question));
    }

    /** 发布、停用或转为草稿。 */
    @PutMapping("/manage/{id}/status")
    public Result<Map<String, Object>> changeStatus(@PathVariable Long id,
                                                    @RequestBody Map<String, Object> body) {
        QuestionBank question = requireOwnedComposite(id, requireTeacher());
        String status = String.valueOf(body.getOrDefault("status", "")).trim().toUpperCase(Locale.ROOT);
        String type = switch (status) {
            case "DRAFT" -> TYPE_DRAFT;
            case "PUBLISHED" -> TYPE_PUBLISHED;
            case "DISABLED" -> TYPE_DISABLED;
            default -> throw new IllegalArgumentException("状态仅支持 DRAFT、PUBLISHED、DISABLED");
        };
        question.setQuestionType(type);
        questionBankMapper.updateById(question);
        return Result.ok(toManageDetail(question));
    }

    /** 仅草稿允许删除，已发布或已停用的题目可继续保留用于追溯。 */
    @DeleteMapping("/manage/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        QuestionBank question = requireOwnedComposite(id, requireTeacher());
        if (!TYPE_DRAFT.equals(question.getQuestionType())) {
            throw new IllegalStateException("仅草稿可以删除；已发布题目请先停用");
        }
        questionBankMapper.deleteById(id);
        return Result.ok();
    }

    /** 学生端只读取本学科已发布题组，并合并为学生练习组件需要的数据结构。 */
    @GetMapping("/published")
    public Result<List<Map<String, Object>>> published(@RequestParam String subject) {
        SysUser student = subjectContext.current();
        if (student == null || !"STUDENT".equals(student.getRole())) {
            throw new SecurityException("仅学生可读取综合题练习");
        }
        if (subject == null || subject.isBlank()) throw new IllegalArgumentException("请选择学科");
        List<QuestionBank> rows = questionBankMapper.selectList(new QueryWrapper<QuestionBank>()
                .eq("subject", subject.trim())
                .eq("question_type", TYPE_PUBLISHED)
                .orderByDesc("id"));
        List<Map<String, Object>> result = new ArrayList<>();
        for (QuestionBank row : rows) result.add(toPublicQuestion(row));
        return Result.ok(result);
    }

    private SysUser requireTeacher() {
        SysUser user = subjectContext.current();
        if (user == null || !"TEACHER".equals(user.getRole())) {
            throw new SecurityException("仅教师可管理综合大题");
        }
        if (user.getSubject() == null || user.getSubject().isBlank()) {
            throw new IllegalStateException("教师账号尚未分配学科，请联系管理员");
        }
        return user;
    }

    private QuestionBank requireOwnedComposite(Long id, SysUser teacher) {
        QuestionBank question = questionBankMapper.selectById(id);
        if (question == null || !COMPOSITE_TYPES.contains(question.getQuestionType())) {
            throw new IllegalArgumentException("综合大题不存在");
        }
        if (!teacher.getSubject().equals(question.getSubject())) {
            throw new SecurityException("不能管理其他学科的综合大题");
        }
        return question;
    }

    private QuestionBank validatedQuestion(Map<String, Object> body, String subject) {
        JsonNode content = readObject(body.get("content"), "题目内容");
        JsonNode answer = readObject(body.get("answer"), "答案内容");
        String title = requiredText(content, "title", "题组标题", 200);
        String material = requiredText(content, "material", "共用题干", 12000);
        String conceptName = requiredText(body, "conceptName", "知识点", 200);
        String difficulty = requiredText(body, "difficulty", "难度", 10);
        if (!DIFFICULTIES.contains(difficulty)) throw new IllegalArgumentException("难度仅支持易、中、难");

        int estimatedMinutes = content.path("estimatedMinutes").isNumber()
                ? content.path("estimatedMinutes").asInt() : 10;
        if (estimatedMinutes < 1 || estimatedMinutes > 180) {
            throw new IllegalArgumentException("预计用时须在 1 到 180 分钟之间");
        }
        JsonNode questions = content.get("questions");
        if (questions == null || !questions.isArray() || questions.isEmpty()) {
            throw new IllegalArgumentException("至少需要一个小问");
        }
        if (questions.size() > 30) throw new IllegalArgumentException("每套综合题最多 30 个小问");

        ObjectNode cleanContent = objectMapper.createObjectNode();
        cleanContent.put("schemaVersion", 1);
        cleanContent.put("title", title);
        cleanContent.put("material", material);
        cleanContent.put("estimatedMinutes", estimatedMinutes);
        ArrayNode cleanQuestions = cleanContent.putArray("questions");
        ObjectNode cleanAnswers = objectMapper.createObjectNode();
        Set<String> ids = new HashSet<>();

        for (int i = 0; i < questions.size(); i++) {
            JsonNode item = questions.get(i);
            if (!item.isObject()) throw new IllegalArgumentException("第 " + (i + 1) + " 问格式不正确");
            String id = requiredText(item, "id", "第 " + (i + 1) + " 问 ID", 80);
            if (!ids.add(id)) throw new IllegalArgumentException("小问 ID 不能重复：" + id);
            String questionTitle = requiredText(item, "title", "第 " + (i + 1) + " 问题目", 4000);
            String relation = optionalText(item, "relation", 1000);
            JsonNode itemAnswer = answer.get(id);
            if (itemAnswer == null || !itemAnswer.isObject()) {
                throw new IllegalArgumentException("第 " + (i + 1) + " 问缺少对应答案");
            }
            String referenceAnswer = optionalText(itemAnswer, "referenceAnswer", 8000);
            String answerImage = optionalText(itemAnswer, "answerImage", 1000);
            if (!answerImage.isBlank() && !answerImage.startsWith("/uploads/answer-images/")) {
                throw new IllegalArgumentException("答案图片地址不正确，请重新上传");
            }
            if (referenceAnswer.isBlank() && answerImage.isBlank()) {
                throw new IllegalArgumentException("第 " + (i + 1) + " 问请填写文字答案或上传答案图片");
            }
            String quickSolution = optionalText(itemAnswer, "quickSolution", 4000);
            if (quickSolution.isBlank()) quickSolution = referenceAnswer.isBlank() ? "请查看参考答案图片。" : referenceAnswer;

            ObjectNode cleanQuestion = cleanQuestions.addObject();
            cleanQuestion.put("id", id);
            cleanQuestion.put("title", questionTitle);
            cleanQuestion.put("relation", relation);
            ObjectNode cleanAnswer = cleanAnswers.putObject(id);
            cleanAnswer.put("referenceAnswer", referenceAnswer);
            cleanAnswer.put("answerImage", answerImage);
            cleanAnswer.set("accepted", cleanStringArray(itemAnswer.get("accepted"), false, 30, 500, "可接受答案"));
            cleanAnswer.set("required", cleanRequiredGroups(itemAnswer.get("required")));
            ArrayNode hints = cleanStringArray(itemAnswer.get("hints"), false, 6, 1000, "提示");
            if (hints.isEmpty()) hints.add("先回顾本题涉及的核心概念，再尝试写出关键结论。");
            cleanAnswer.set("hints", hints);
            cleanAnswer.put("quickSolution", quickSolution);
        }

        QuestionBank result = new QuestionBank();
        result.setSubject(subject);
        result.setConceptName(conceptName);
        result.setDifficulty(difficulty);
        try {
            result.setContent(objectMapper.writeValueAsString(cleanContent));
            result.setAnswer(objectMapper.writeValueAsString(cleanAnswers));
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("题目内容无法序列化", e);
        }
        requireTextStorage(result.getContent(), "题目内容");
        requireTextStorage(result.getAnswer(), "答案内容");
        return result;
    }

    private Map<String, Object> toSummary(QuestionBank row) {
        JsonNode content = readStoredObject(row.getContent(), "题目内容");
        Map<String, Object> result = baseDetail(row);
        result.put("title", content.path("title").asText("未命名综合题"));
        result.put("estimatedMinutes", content.path("estimatedMinutes").asInt(10));
        result.put("questionCount", content.path("questions").isArray() ? content.path("questions").size() : 0);
        result.put("status", statusOf(row.getQuestionType()));
        return result;
    }

    private Map<String, Object> toManageDetail(QuestionBank row) {
        Map<String, Object> result = baseDetail(row);
        result.put("status", statusOf(row.getQuestionType()));
        result.put("content", readStoredObject(row.getContent(), "题目内容"));
        result.put("answer", readStoredObject(row.getAnswer(), "答案内容"));
        return result;
    }

    private Map<String, Object> baseDetail(QuestionBank row) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", row.getId());
        result.put("subject", row.getSubject());
        result.put("conceptName", row.getConceptName());
        result.put("difficulty", row.getDifficulty());
        result.put("questionType", row.getQuestionType());
        result.put("createTime", row.getCreateTime());
        return result;
    }

    private Map<String, Object> toPublicQuestion(QuestionBank row) {
        JsonNode content = readStoredObject(row.getContent(), "题目内容");
        JsonNode answers = readStoredObject(row.getAnswer(), "答案内容");
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", "db-" + row.getId());
        result.put("subject", row.getSubject());
        result.put("title", content.path("title").asText());
        result.put("difficulty", row.getDifficulty());
        result.put("concept", row.getConceptName());
        result.put("material", content.path("material").asText());
        result.put("estimatedMinutes", content.path("estimatedMinutes").asInt(10));
        List<Map<String, Object>> questions = new ArrayList<>();
        for (JsonNode item : content.path("questions")) {
            String id = item.path("id").asText();
            JsonNode answer = answers.path(id);
            Map<String, Object> question = new LinkedHashMap<>();
            question.put("id", id);
            question.put("title", item.path("title").asText());
            question.put("relation", item.path("relation").asText(""));
            question.put("accepted", objectMapper.convertValue(answer.path("accepted"), List.class));
            question.put("required", objectMapper.convertValue(answer.path("required"), List.class));
            question.put("hints", objectMapper.convertValue(answer.path("hints"), List.class));
            question.put("quickSolution", answer.path("quickSolution").asText());
            question.put("referenceAnswer", answer.path("referenceAnswer").asText());
            question.put("answerImage", answer.path("answerImage").asText(""));
            questions.add(question);
        }
        result.put("questions", questions);
        return result;
    }

    private String statusOf(String type) {
        return switch (type) {
            case TYPE_PUBLISHED -> "PUBLISHED";
            case TYPE_DISABLED -> "DISABLED";
            default -> "DRAFT";
        };
    }

    private JsonNode readObject(Object value, String label) {
        if (value == null) throw new IllegalArgumentException(label + "不能为空");
        try {
            JsonNode node = value instanceof String text ? objectMapper.readTree(text) : objectMapper.valueToTree(value);
            if (!node.isObject()) throw new IllegalArgumentException(label + "格式不正确");
            return node;
        } catch (JsonProcessingException | IllegalArgumentException e) {
            throw new IllegalArgumentException(label + "格式不正确", e);
        }
    }

    private JsonNode readStoredObject(String value, String label) {
        try {
            JsonNode node = objectMapper.readTree(value);
            if (node == null || !node.isObject()) throw new IllegalStateException(label + "数据格式损坏");
            return node;
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(label + "数据格式损坏", e);
        }
    }

    private String requiredText(JsonNode node, String field, String label, int maxLength) {
        return validateLength(node.path(field).asText("").trim(), label, maxLength, true);
    }

    private String requiredText(Map<String, Object> node, String field, String label, int maxLength) {
        Object value = node.get(field);
        return validateLength(value == null ? "" : String.valueOf(value).trim(), label, maxLength, true);
    }

    private String optionalText(JsonNode node, String field, int maxLength) {
        return validateLength(node.path(field).asText("").trim(), field, maxLength, false);
    }

    private String validateLength(String value, String label, int maxLength, boolean required) {
        if (required && value.isBlank()) throw new IllegalArgumentException(label + "不能为空");
        if (value.length() > maxLength) throw new IllegalArgumentException(label + "不能超过 " + maxLength + " 个字符");
        return value;
    }

    private ArrayNode cleanStringArray(JsonNode value, boolean allowGroups, int maxItems,
                                       int maxLength, String label) {
        ArrayNode result = objectMapper.createArrayNode();
        if (value == null || value.isNull()) return result;
        if (!value.isArray() || value.size() > maxItems) {
            throw new IllegalArgumentException(label + "格式不正确或数量过多");
        }
        for (JsonNode item : value) {
            if (!item.isTextual()) throw new IllegalArgumentException(label + "必须是文本列表");
            result.add(validateLength(item.asText().trim(), label, maxLength, true));
        }
        return result;
    }

    private ArrayNode cleanRequiredGroups(JsonNode value) {
        ArrayNode result = objectMapper.createArrayNode();
        if (value == null || value.isNull()) return result;
        if (!value.isArray() || value.size() > 30) throw new IllegalArgumentException("必答关键词格式不正确或数量过多");
        for (JsonNode group : value) {
            if (group.isTextual()) {
                result.add(cleanStringArray(objectMapper.createArrayNode().add(group), false, 20, 500, "必答关键词"));
            } else {
                result.add(cleanStringArray(group, false, 20, 500, "必答关键词"));
            }
        }
        return result;
    }

    private void requireTextStorage(String value, String label) {
        if (value.getBytes(StandardCharsets.UTF_8).length > 60000) {
            throw new IllegalArgumentException(label + "过长，请拆分题组或精简文本");
        }
    }
}
