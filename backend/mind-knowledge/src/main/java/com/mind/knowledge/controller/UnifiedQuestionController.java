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
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.*;

/**
 * 四种练习的统一题库。复用 question_bank，不新增表或字段。
 * question_type 保存练习模式与状态，结构化内容保存在 content / answer 中。
 */
@RestController
@RequestMapping("/api/unified-question")
public class UnifiedQuestionController {

    private static final Set<String> MODES = Set.of("NORMAL", "COMPOSITE", "LINKED", "QUICK");
    private static final Set<String> DIFFICULTIES = Set.of("易", "中", "难");

    private final QuestionBankMapper questionBankMapper;
    private final SubjectContext subjectContext;
    private final ObjectMapper objectMapper;
    private final RestTemplate restTemplate;
    private final String aiServiceUrl;

    public UnifiedQuestionController(QuestionBankMapper questionBankMapper,
                                     SubjectContext subjectContext,
                                     ObjectMapper objectMapper,
                                     @Value("${ai.service.url:http://localhost:8000}") String aiServiceUrl) {
        this.questionBankMapper = questionBankMapper;
        this.subjectContext = subjectContext;
        this.objectMapper = objectMapper;
        this.aiServiceUrl = aiServiceUrl;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5000);
        factory.setReadTimeout(180000);
        this.restTemplate = new RestTemplate(factory);
    }

    @GetMapping("/manage")
    public Result<List<Map<String, Object>>> manageList(@RequestParam(required = false) String mode,
                                                        @RequestParam(required = false) String status,
                                                        @RequestParam(required = false) String keyword) {
        SysUser teacher = requireTeacher();
        QueryWrapper<QuestionBank> query = new QueryWrapper<QuestionBank>()
                .eq("subject", teacher.getSubject()).orderByDesc("id");
        if (keyword != null && !keyword.isBlank()) {
            query.and(w -> w.like("content", keyword.trim()).or().like("concept_name", keyword.trim()));
        }
        List<Map<String, Object>> result = new ArrayList<>();
        for (QuestionBank row : questionBankMapper.selectList(query)) {
            if (mode != null && !mode.isBlank() && !modeOf(row).equals(mode)) continue;
            if (status != null && !status.isBlank() && !statusOf(row.getQuestionType()).equals(status)) continue;
            result.add(toSummary(row));
        }
        return Result.ok(result);
    }

    @GetMapping("/manage/{id}")
    public Result<Map<String, Object>> manageDetail(@PathVariable Long id) {
        return Result.ok(toManageDetail(requireOwned(id, requireTeacher())));
    }

    @PostMapping("/manage")
    public Result<Map<String, Object>> create(@RequestBody Map<String, Object> body) {
        SysUser teacher = requireTeacher();
        QuestionBank question = validatedQuestion(body, teacher.getSubject());
        question.setQuestionType(typeFor(modeOf(body), "DRAFT"));
        question.setCreateTime(LocalDateTime.now());
        questionBankMapper.insert(question);
        return Result.ok(toManageDetail(question));
    }

    @PutMapping("/manage/{id}")
    public Result<Map<String, Object>> update(@PathVariable Long id,
                                              @RequestBody Map<String, Object> body) {
        SysUser teacher = requireTeacher();
        QuestionBank existing = requireOwned(id, teacher);
        if (!modeOf(body).equals(modeOf(existing))) throw new IllegalArgumentException("编辑时不能改变练习模式");
        QuestionBank question = validatedQuestion(body, teacher.getSubject());
        question.setId(id);
        question.setQuestionType(existing.getQuestionType());
        question.setCreateTime(existing.getCreateTime());
        questionBankMapper.updateById(question);
        return Result.ok(toManageDetail(question));
    }

    @PutMapping("/manage/{id}/status")
    public Result<Map<String, Object>> changeStatus(@PathVariable Long id,
                                                    @RequestBody Map<String, Object> body) {
        QuestionBank question = requireOwned(id, requireTeacher());
        String status = String.valueOf(body.getOrDefault("status", "")).trim().toUpperCase(Locale.ROOT);
        if (!Set.of("DRAFT", "PUBLISHED", "DISABLED").contains(status)) {
            throw new IllegalArgumentException("状态仅支持 DRAFT、PUBLISHED、DISABLED");
        }
        question.setQuestionType(typeFor(modeOf(question), status));
        questionBankMapper.updateById(question);
        return Result.ok(toManageDetail(question));
    }

    @DeleteMapping("/manage/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        QuestionBank question = requireOwned(id, requireTeacher());
        if (!"DRAFT".equals(statusOf(question.getQuestionType()))) {
            throw new IllegalStateException("仅草稿可以删除；已发布题目请先停用或转为草稿");
        }
        questionBankMapper.deleteById(id);
        return Result.ok();
    }

    /** AI 只生成草稿，教师必须在管理页面审核后手动发布。 */
    @PostMapping("/ai-generate")
    public Result<List<Map<String, Object>>> aiGenerate(@RequestBody Map<String, Object> body) {
        SysUser teacher = requireTeacher();
        String mode = modeOf(body);
        int count = Integer.parseInt(String.valueOf(body.getOrDefault("count", "1")));
        if (count < 1 || count > 5) throw new IllegalArgumentException("每次生成数量须为 1 到 5");
        if ((mode.equals("COMPOSITE") || mode.equals("LINKED")) && count > 2) {
            throw new IllegalArgumentException("综合大题和关联填空每次最多生成 2 套");
        }
        Map<String, Object> request = new LinkedHashMap<>(body);
        request.put("subject", teacher.getSubject());
        request.put("mode", mode);
        request.put("count", count);
        try {
            Map<String, Object> response = restTemplate.postForObject(
                    aiServiceUrl + "/api/question-generate", request, Map.class);
            Object value = response == null ? null : response.get("items");
            if (!(value instanceof List<?> items) || items.isEmpty()) {
                return Result.error("AI 未生成可保存的题目，请调整知识点后重试");
            }
            List<Map<String, Object>> saved = new ArrayList<>();
            for (Object item : items.stream().limit(count).toList()) {
                if (!(item instanceof Map<?, ?>)) continue;
                @SuppressWarnings("unchecked")
                Map<String, Object> draft = new LinkedHashMap<>((Map<String, Object>) item);
                draft.put("mode", mode);
                QuestionBank question = validatedQuestion(draft, teacher.getSubject());
                question.setQuestionType(typeFor(mode, "DRAFT"));
                question.setCreateTime(LocalDateTime.now());
                questionBankMapper.insert(question);
                saved.add(toSummary(question));
            }
            if (saved.isEmpty()) return Result.error("AI 返回内容未通过格式校验，请重试");
            return Result.ok(saved);
        } catch (RestClientException e) {
            return Result.error("AI 出题服务暂时不可用，请稍后重试或手动录入");
        }
    }

    /** 上传文档并转发给 AI 提取题目；返回前逐题校验，统一只保存为草稿。 */
    @PostMapping(value = "/import-file", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Result<List<Map<String, Object>>> importFile(@RequestPart("file") MultipartFile file,
                                                        @RequestParam String mode,
                                                        @RequestParam String conceptName,
                                                        @RequestParam(defaultValue = "中") String difficulty,
                                                        @RequestParam(defaultValue = "5") int count,
                                                        @RequestParam(defaultValue = "") String requirement) {
        SysUser teacher = requireTeacher();
        mode = modeOf(Map.of("mode", mode));
        if (conceptName == null || conceptName.isBlank()) throw new IllegalArgumentException("请填写知识点");
        if (!DIFFICULTIES.contains(difficulty)) throw new IllegalArgumentException("难度仅支持易、中、难");
        if (count < 1 || count > 5) throw new IllegalArgumentException("每次提取数量须为 1 到 5");
        if ((mode.equals("COMPOSITE") || mode.equals("LINKED")) && count > 2) {
            throw new IllegalArgumentException("综合大题和关联填空每次最多提取 2 套");
        }
        String filename = file.getOriginalFilename() == null ? "" : file.getOriginalFilename();
        String extension = filename.contains(".") ? filename.substring(filename.lastIndexOf('.')).toLowerCase(Locale.ROOT) : "";
        if (!Set.of(".pdf", ".docx", ".txt").contains(extension)) {
            throw new IllegalArgumentException("仅支持 PDF、DOCX、TXT 文件；旧版 DOC 请先另存为 DOCX");
        }
        if (file.isEmpty()) throw new IllegalArgumentException("上传文件为空");
        if (file.getSize() > 20L * 1024 * 1024) throw new IllegalArgumentException("文件不能超过 20 MB");
        try {
            ByteArrayResource resource = new ByteArrayResource(file.getBytes()) {
                @Override public String getFilename() { return filename; }
            };
            HttpHeaders fileHeaders = new HttpHeaders();
            fileHeaders.setContentType(file.getContentType() == null
                    ? MediaType.APPLICATION_OCTET_STREAM : MediaType.parseMediaType(file.getContentType()));
            MultiValueMap<String, Object> parts = new LinkedMultiValueMap<>();
            parts.add("file", new HttpEntity<>(resource, fileHeaders));
            parts.add("mode", mode);
            parts.add("subject", teacher.getSubject());
            parts.add("conceptName", conceptName.trim());
            parts.add("difficulty", difficulty);
            parts.add("count", String.valueOf(count));
            parts.add("requirement", requirement);
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.MULTIPART_FORM_DATA);
            Map<String, Object> response = restTemplate.postForObject(aiServiceUrl + "/api/question-import",
                    new HttpEntity<>(parts, headers), Map.class);
            Object value = response == null ? null : response.get("items");
            if (!(value instanceof List<?> items) || items.isEmpty()) {
                return Result.error("AI 未从文档中整理出可保存的题目，请检查文档内容或调整练习模式");
            }
            List<Map<String, Object>> saved = new ArrayList<>();
            for (Object item : items.stream().limit(count).toList()) {
                if (!(item instanceof Map<?, ?>)) continue;
                @SuppressWarnings("unchecked")
                Map<String, Object> draft = new LinkedHashMap<>((Map<String, Object>) item);
                draft.put("mode", mode);
                QuestionBank question = validatedQuestion(draft, teacher.getSubject());
                question.setQuestionType(typeFor(mode, "DRAFT"));
                question.setCreateTime(LocalDateTime.now());
                questionBankMapper.insert(question);
                saved.add(toSummary(question));
            }
            if (saved.isEmpty()) return Result.error("提取结果未通过题目格式校验，请调整文档后重试");
            return Result.ok(saved);
        } catch (IOException e) {
            return Result.error("读取上传文件失败，请重新选择文件");
        } catch (RestClientException e) {
            return Result.error("AI 文档提取服务暂时不可用，请稍后重试或手动录入");
        }
    }

    /** 学生端关联填空、快速练习只读取已发布内容。 */
    @GetMapping("/published")
    public Result<List<Map<String, Object>>> published(@RequestParam String mode,
                                                       @RequestParam String subject) {
        SysUser student = subjectContext.current();
        if (student == null || !"STUDENT".equals(student.getRole())) {
            throw new SecurityException("仅学生可读取练习内容");
        }
        if (!mode.equals("LINKED") && !mode.equals("QUICK")) {
            throw new IllegalArgumentException("该接口仅用于关联填空和快速练习");
        }
        List<QuestionBank> rows = questionBankMapper.selectList(new QueryWrapper<QuestionBank>()
                .eq("subject", subject == null ? "" : subject.trim())
                .eq("question_type", typeFor(mode, "PUBLISHED"))
                .orderByDesc("id"));
        List<Map<String, Object>> result = new ArrayList<>();
        for (QuestionBank row : rows) result.add(toPublicQuestion(row, mode));
        return Result.ok(result);
    }

    private SysUser requireTeacher() {
        SysUser user = subjectContext.current();
        if (user == null || !"TEACHER".equals(user.getRole())) {
            throw new SecurityException("仅教师可管理题库");
        }
        if (user.getSubject() == null || user.getSubject().isBlank()) {
            throw new IllegalStateException("教师账号尚未分配学科，请联系管理员");
        }
        return user;
    }

    private QuestionBank requireOwned(Long id, SysUser teacher) {
        QuestionBank question = questionBankMapper.selectById(id);
        if (question == null) throw new IllegalArgumentException("题目不存在");
        if (!teacher.getSubject().equals(question.getSubject())) {
            throw new SecurityException("不能管理其他学科的题目");
        }
        return question;
    }

    private QuestionBank validatedQuestion(Map<String, Object> body, String subject) {
        String mode = modeOf(body);
        String conceptName = requiredText(String.valueOf(body.getOrDefault("conceptName", "")), "知识点", 200);
        String difficulty = requiredText(String.valueOf(body.getOrDefault("difficulty", "")), "难度", 10);
        if (!DIFFICULTIES.contains(difficulty)) throw new IllegalArgumentException("难度仅支持易、中、难");
        QuestionBank result = new QuestionBank();
        result.setSubject(subject);
        result.setConceptName(conceptName);
        result.setDifficulty(difficulty);
        if (mode.equals("NORMAL")) {
            result.setContent(requiredText(String.valueOf(body.getOrDefault("content", "")), "题目", 12000));
            Object answerValue = body.get("answer");
            if (answerValue instanceof Map<?, ?>) {
                result.setAnswer(writeJson(cleanAnswer(readObject(answerValue, "答案内容"))));
            } else {
                result.setAnswer(requiredText(String.valueOf(body.getOrDefault("answer", "")), "参考答案", 8000));
            }
            return result;
        }

        JsonNode content = readObject(body.get("content"), "题目内容");
        JsonNode answer = readObject(body.get("answer"), "答案内容");
        String title = requiredText(content, "title", "题目标题", 200);
        String material = optionalText(content, "material", 12000);
        if ((mode.equals("COMPOSITE") || mode.equals("LINKED")) && material.isBlank()) {
            throw new IllegalArgumentException("共用题干不能为空");
        }
        ObjectNode cleanContent = objectMapper.createObjectNode();
        cleanContent.put("schemaVersion", 1);
        cleanContent.put("title", title);
        cleanContent.put("material", material);
        int estimatedMinutes = content.path("estimatedMinutes").isNumber()
                ? content.path("estimatedMinutes").asInt() : 10;
        if (estimatedMinutes < 1 || estimatedMinutes > 180) throw new IllegalArgumentException("预计用时须为 1 到 180 分钟");
        cleanContent.put("estimatedMinutes", estimatedMinutes);

        if (mode.equals("QUICK")) {
            result.setAnswer(writeJson(cleanAnswer(answer)));
        } else {
            String collection = mode.equals("LINKED") ? "blanks" : "questions";
            String itemTitle = mode.equals("LINKED") ? "label" : "title";
            JsonNode items = content.get(collection);
            if (items == null || !items.isArray() || items.isEmpty()) throw new IllegalArgumentException("至少需要一个小问或填空");
            if (items.size() > 30) throw new IllegalArgumentException("每套题最多 30 个小问或填空");
            ArrayNode cleanItems = cleanContent.putArray(collection);
            ObjectNode cleanAnswers = objectMapper.createObjectNode();
            Set<String> ids = new HashSet<>();
            for (int i = 0; i < items.size(); i++) {
                JsonNode item = items.get(i);
                if (!item.isObject()) throw new IllegalArgumentException("第 " + (i + 1) + " 项格式不正确");
                String id = optionalText(item, "id", 80);
                if (id.isBlank()) id = "q" + (i + 1);
                if (!ids.add(id)) throw new IllegalArgumentException("小问 ID 不能重复：" + id);
                String text = requiredText(item, itemTitle, "第 " + (i + 1) + " 项内容", 4000);
                ObjectNode cleanItem = cleanItems.addObject();
                cleanItem.put("id", id);
                cleanItem.put(itemTitle, text);
                cleanItem.put("relation", optionalText(item, "relation", 1000));
                JsonNode itemAnswer = answer.get(id);
                if (itemAnswer == null || !itemAnswer.isObject()) {
                    throw new IllegalArgumentException("第 " + (i + 1) + " 项缺少对应答案");
                }
                cleanAnswers.set(id, cleanAnswer(itemAnswer));
            }
            result.setAnswer(writeJson(cleanAnswers));
        }
        result.setContent(writeJson(cleanContent));
        requireTextStorage(result.getContent(), "题目内容");
        requireTextStorage(result.getAnswer(), "答案内容");
        return result;
    }

    private ObjectNode cleanAnswer(JsonNode answer) {
        ObjectNode clean = objectMapper.createObjectNode();
        String reference = optionalText(answer, "referenceAnswer", 8000);
        String answerImage = optionalText(answer, "answerImage", 1000);
        if (!answerImage.isBlank() && !answerImage.startsWith("/uploads/answer-images/")) {
            throw new IllegalArgumentException("答案图片地址不正确，请重新上传");
        }
        if (reference.isBlank() && answerImage.isBlank()) {
            throw new IllegalArgumentException("请填写文字参考答案或上传答案图片");
        }
        clean.put("referenceAnswer", reference);
        clean.put("answerImage", answerImage);
        clean.set("accepted", cleanStringArray(answer.get("accepted"), 30, 500, "可接受答案"));
        clean.set("required", cleanRequiredGroups(answer.get("required")));
        ArrayNode hints = cleanStringArray(answer.get("hints"), 6, 1000, "提示");
        if (hints.isEmpty()) hints.add("先回顾本题涉及的核心概念，再尝试写出关键结论。");
        clean.set("hints", hints);
        String quickSolution = optionalText(answer, "quickSolution", 4000);
        if (quickSolution.isBlank()) quickSolution = reference.isBlank() ? "请查看参考答案图片。" : reference;
        clean.put("quickSolution", quickSolution);
        return clean;
    }

    private Map<String, Object> toSummary(QuestionBank row) {
        Map<String, Object> result = baseDetail(row);
        String mode = modeOf(row);
        result.put("mode", mode);
        result.put("status", statusOf(row.getQuestionType()));
        if (mode.equals("NORMAL")) {
            result.put("title", row.getContent());
            result.put("questionCount", 1);
        } else {
            JsonNode content = readStoredObject(row.getContent());
            result.put("title", content.path("title").asText("未命名题目"));
            String collection = mode.equals("LINKED") ? "blanks" : "questions";
            result.put("questionCount", mode.equals("QUICK") ? 1 :
                    content.path(collection).isArray() ? content.path(collection).size() : 0);
            result.put("estimatedMinutes", content.path("estimatedMinutes").asInt(10));
        }
        return result;
    }

    private Map<String, Object> toManageDetail(QuestionBank row) {
        Map<String, Object> result = baseDetail(row);
        result.put("mode", modeOf(row));
        result.put("status", statusOf(row.getQuestionType()));
        if (modeOf(row).equals("NORMAL")) {
            result.put("content", row.getContent());
            String answer = row.getAnswer() == null ? "" : row.getAnswer();
            if (answer.trim().startsWith("{")) {
                try { result.put("answer", readStoredObject(answer)); }
                catch (IllegalStateException ignored) { result.put("answer", answer); }
            } else {
                result.put("answer", answer);
            }
        } else {
            result.put("content", readStoredObject(row.getContent()));
            result.put("answer", readStoredObject(row.getAnswer()));
        }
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

    private Map<String, Object> toPublicQuestion(QuestionBank row, String mode) {
        JsonNode content = readStoredObject(row.getContent());
        JsonNode answers = readStoredObject(row.getAnswer());
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", "db-" + row.getId());
        result.put("subject", row.getSubject());
        result.put("title", content.path("title").asText());
        result.put("concept", row.getConceptName());
        result.put("difficulty", row.getDifficulty());
        result.put("material", content.path("material").asText());
        if (mode.equals("QUICK")) {
            result.putAll(publicAnswer(answers));
            return result;
        }
        List<Map<String, Object>> blanks = new ArrayList<>();
        for (JsonNode item : content.path("blanks")) {
            Map<String, Object> blank = new LinkedHashMap<>();
            blank.put("id", item.path("id").asText());
            blank.put("label", item.path("label").asText());
            blank.put("relation", item.path("relation").asText(""));
            blank.putAll(publicAnswer(answers.path(item.path("id").asText())));
            blanks.add(blank);
        }
        result.put("blanks", blanks);
        return result;
    }

    private Map<String, Object> publicAnswer(JsonNode answer) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("accepted", objectMapper.convertValue(answer.path("accepted"), List.class));
        result.put("required", objectMapper.convertValue(answer.path("required"), List.class));
        result.put("hints", objectMapper.convertValue(answer.path("hints"), List.class));
        result.put("quickSolution", answer.path("quickSolution").asText());
        result.put("referenceAnswer", answer.path("referenceAnswer").asText());
        result.put("answerImage", answer.path("answerImage").asText(""));
        return result;
    }

    private String modeOf(Map<String, Object> body) {
        String mode = String.valueOf(body.getOrDefault("mode", "")).trim().toUpperCase(Locale.ROOT);
        if (!MODES.contains(mode)) throw new IllegalArgumentException("练习模式不正确");
        return mode;
    }

    private String modeOf(QuestionBank row) {
        String type = row.getQuestionType() == null ? "" : row.getQuestionType();
        if (type.startsWith("综合大题")) return "COMPOSITE";
        if (type.startsWith("关联填空")) return "LINKED";
        if (type.startsWith("快速练习")) return "QUICK";
        return "NORMAL";
    }

    private String typeFor(String mode, String status) {
        String label = switch (mode) {
            case "COMPOSITE" -> "综合大题";
            case "LINKED" -> "关联填空";
            case "QUICK" -> "快速练习";
            default -> "普通练习";
        };
        return switch (status) {
            case "DRAFT" -> label + "_草稿";
            case "DISABLED" -> label + "_停用";
            default -> label;
        };
    }

    private String statusOf(String type) {
        if (type != null && type.endsWith("_草稿")) return "DRAFT";
        if (type != null && type.endsWith("_停用")) return "DISABLED";
        return "PUBLISHED";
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

    private JsonNode readStoredObject(String value) {
        try {
            JsonNode node = objectMapper.readTree(value);
            if (node == null || !node.isObject()) throw new IllegalStateException("题目数据格式损坏");
            return node;
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("题目数据格式损坏", e);
        }
    }

    private String writeJson(JsonNode value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("题目内容无法序列化", e);
        }
    }

    private String requiredText(JsonNode node, String field, String label, int maxLength) {
        return requiredText(node.path(field).asText(""), label, maxLength);
    }

    private String optionalText(JsonNode node, String field, int maxLength) {
        String value = node.path(field).asText("").trim();
        if (value.length() > maxLength) throw new IllegalArgumentException(field + "不能超过 " + maxLength + " 个字符");
        return value;
    }

    private String requiredText(String value, String label, int maxLength) {
        String clean = value == null ? "" : value.trim();
        if (clean.isBlank()) throw new IllegalArgumentException(label + "不能为空");
        if (clean.length() > maxLength) throw new IllegalArgumentException(label + "不能超过 " + maxLength + " 个字符");
        return clean;
    }

    private ArrayNode cleanStringArray(JsonNode value, int maxItems, int maxLength, String label) {
        ArrayNode result = objectMapper.createArrayNode();
        if (value == null || value.isNull()) return result;
        if (!value.isArray() || value.size() > maxItems) throw new IllegalArgumentException(label + "格式不正确或数量过多");
        for (JsonNode item : value) {
            if (!item.isTextual()) throw new IllegalArgumentException(label + "必须是文本列表");
            result.add(requiredText(item.asText(), label, maxLength));
        }
        return result;
    }

    private ArrayNode cleanRequiredGroups(JsonNode value) {
        ArrayNode result = objectMapper.createArrayNode();
        if (value == null || value.isNull()) return result;
        if (!value.isArray() || value.size() > 30) throw new IllegalArgumentException("必答关键词格式不正确或数量过多");
        for (JsonNode group : value) {
            if (group.isTextual()) result.add(cleanStringArray(objectMapper.createArrayNode().add(group), 20, 500, "必答关键词"));
            else result.add(cleanStringArray(group, 20, 500, "必答关键词"));
        }
        return result;
    }

    private void requireTextStorage(String value, String label) {
        if (value.getBytes(StandardCharsets.UTF_8).length > 60000) {
            throw new IllegalArgumentException(label + "过长，请拆分题组或精简文本");
        }
    }
}
