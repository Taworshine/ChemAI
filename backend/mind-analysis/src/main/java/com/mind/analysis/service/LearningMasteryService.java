package com.mind.analysis.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mind.analysis.entity.PracticeRecord;
import com.mind.analysis.entity.StudentProfile;
import com.mind.knowledge.entity.QuestionBank;
import com.mind.knowledge.mapper.QuestionBankMapper;
import org.springframework.stereotype.Service;

import java.util.*;

/** 根据真实练习记录计算知识点掌握度；对话足迹仅在没有练习数据时作为已掌握记录。 */
@Service
public class LearningMasteryService {

    private final QuestionBankMapper questionBankMapper;
    private final ObjectMapper objectMapper;

    public LearningMasteryService(QuestionBankMapper questionBankMapper, ObjectMapper objectMapper) {
        this.questionBankMapper = questionBankMapper;
        this.objectMapper = objectMapper;
    }

    public Map<Long, Map<String, Map<String, Object>>> calculate(
            List<PracticeRecord> records, List<StudentProfile> profiles) {
        Map<Long, Map<String, MutableMastery>> values = new HashMap<>();
        for (StudentProfile profile : profiles) {
            if (profile.getStudentId() == null || isBlank(profile.getFootprint())) continue;
            MutableMastery value = values.computeIfAbsent(profile.getStudentId(), k -> new LinkedHashMap<>())
                    .computeIfAbsent(profile.getFootprint().trim(), k -> new MutableMastery());
            value.subject = profile.getSubject();
            value.fromFootprint = true;
        }

        Map<String, String> questionConcepts = new HashMap<>();
        for (QuestionBank question : questionBankMapper.selectList(null)) {
            questionConcepts.put(String.valueOf(question.getId()), question.getConceptName());
        }
        List<PracticeRecord> ordered = new ArrayList<>(records == null ? List.of() : records);
        ordered.sort(Comparator.comparing(PracticeRecord::getCreateTime,
                        Comparator.nullsFirst(Comparator.naturalOrder()))
                .thenComparing(PracticeRecord::getId, Comparator.nullsFirst(Comparator.naturalOrder())));
        for (PracticeRecord record : ordered) {
            if (record.getStudentId() == null) continue;
            for (JsonNode detail : readDetails(record.getDetail())) {
                String concept = text(detail, "conceptName");
                String questionId = text(detail, "questionId");
                if (isBlank(concept) && questionId.startsWith("db-")) questionId = questionId.substring(3);
                if (isBlank(concept)) concept = questionConcepts.getOrDefault(questionId, "");
                if (isBlank(concept)) continue;
                MutableMastery value = values.computeIfAbsent(record.getStudentId(), k -> new LinkedHashMap<>())
                        .computeIfAbsent(concept.trim(), k -> new MutableMastery());
                value.subject = text(detail, "subject");
                if (isBlank(value.subject)) value.subject = record.getSubject();
                value.results.add(detail.path("correct").asBoolean(false));
            }
        }

        Map<Long, Map<String, Map<String, Object>>> result = new LinkedHashMap<>();
        values.forEach((studentId, concepts) -> {
            Map<String, Map<String, Object>> studentResult = new LinkedHashMap<>();
            concepts.forEach((concept, value) -> studentResult.put(concept, value.toMap()));
            result.put(studentId, studentResult);
        });
        return result;
    }

    private List<JsonNode> readDetails(String detail) {
        if (isBlank(detail)) return List.of();
        try {
            JsonNode node = objectMapper.readTree(detail);
            if (!node.isArray()) return List.of();
            List<JsonNode> result = new ArrayList<>();
            node.forEach(result::add);
            return result;
        } catch (Exception ignored) {
            return List.of();
        }
    }

    private static String text(JsonNode node, String field) {
        return node == null ? "" : node.path(field).asText("").trim();
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static final class MutableMastery {
        private final List<Boolean> results = new ArrayList<>();
        private String subject = "";
        private boolean fromFootprint;

        private Map<String, Object> toMap() {
            int attempts = results.size();
            long correct = results.stream().filter(Boolean::booleanValue).count();
            double mastery;
            if (attempts == 0) {
                mastery = fromFootprint ? 1.0 : 0.0;
            } else {
                double overall = (double) correct / attempts;
                List<Boolean> recent = results.subList(Math.max(0, attempts - 5), attempts);
                long recentCorrect = recent.stream().filter(Boolean::booleanValue).count();
                double recentRate = (double) recentCorrect / recent.size();
                mastery = overall * 0.4 + recentRate * 0.6;
            }
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("mastery", Math.round(mastery * 1000) / 1000.0);
            data.put("attempts", attempts);
            data.put("correct", correct);
            data.put("subject", subject);
            data.put("source", attempts > 0 ? "PRACTICE" : "FOOTPRINT");
            return data;
        }
    }
}
