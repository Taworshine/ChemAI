package com.mind.knowledge.controller;

import com.mind.common.Result;
import com.mind.system.entity.SysUser;
import com.mind.system.service.SubjectContext;
import org.neo4j.driver.Driver;
import org.neo4j.driver.Session;
import org.neo4j.driver.Values;
import org.neo4j.driver.types.Node;
import org.neo4j.driver.types.Relationship;
import org.springframework.web.bind.annotation.*;

import java.util.*;

/** 知识管理接口：教师仅能维护本人学科的项目知识节点，不能修改本体。 */
@RestController
@RequestMapping("/api/graph")
public class GraphAdminController {

    private static final String NODE_LABELS = "Concept|QuestionType|ThinkingPath|Misconception";
    private static final String REL_TYPES = "HAS_QUESTION_TYPE|REQUIRES_PATH|COMMON_MISCONCEPTION|PREREQUISITE";

    private final Driver driver;
    private final SubjectContext subjectContext;

    public GraphAdminController(Driver driver, SubjectContext subjectContext) {
        this.driver = driver;
        this.subjectContext = subjectContext;
    }

    private String teacherSubject() {
        SysUser user = subjectContext.current();
        if (user == null || !"TEACHER".equals(user.getRole())) return null;
        if (user.getSubject() == null || user.getSubject().isBlank()) {
            throw new IllegalStateException("教师账号尚未分配学科，请联系管理员");
        }
        return user.getSubject();
    }

    @GetMapping("/subjects")
    public Result<List<String>> subjects() {
        String ownSubject = teacherSubject();
        if (ownSubject != null) return Result.ok(Collections.singletonList(ownSubject));
        List<String> list = new ArrayList<>();
        try (Session session = driver.session()) {
            session.run("MATCH (n) WHERE n:Concept OR n:QuestionType RETURN DISTINCT n.subject AS s ORDER BY s")
                    .forEachRemaining(r -> {
                        if (!r.get("s").isNull()) list.add(r.get("s").asString());
                    });
        }
        return Result.ok(list);
    }

    @GetMapping("/nodes")
    public Result<Map<String, Object>> nodes(@RequestParam(defaultValue = "Concept") String label,
                                               @RequestParam(required = false) String subject,
                                               @RequestParam(required = false) String keyword,
                                               @RequestParam(defaultValue = "1") int page,
                                               @RequestParam(defaultValue = "10") int size) {
        if (!label.matches(NODE_LABELS)) return Result.error("不支持的节点类型: " + label);
        String ownSubject = teacherSubject();
        if (ownSubject != null) subject = ownSubject;
        page = Math.max(1, page);
        size = Math.max(1, Math.min(size, 100));
        Map<String, Object> data = new HashMap<>();
        List<Map<String, Object>> list = new ArrayList<>();
        long total;
        String where = " WHERE ($subject IS NULL OR n.subject = $subject) "
                + " AND ($keyword IS NULL OR toString(n.name) CONTAINS $keyword "
                + " OR toString(n.description) CONTAINS $keyword "
                + " OR toString(n.typicalExample) CONTAINS $keyword) ";
        try (Session session = driver.session()) {
            total = session.run("MATCH (n:" + label + ")" + where + " RETURN count(n) AS c",
                            Values.parameters("subject", subject, "keyword", keyword))
                    .single().get("c").asLong();
            session.run("MATCH (n:" + label + ")" + where + " RETURN n ORDER BY coalesce(n.id, 9999), n.name "
                            + " SKIP $skip LIMIT $limit",
                            Values.parameters("subject", subject, "keyword", keyword,
                                    "skip", (page - 1) * size, "limit", size))
                    .forEachRemaining(r -> {
                        Node n = r.get("n").asNode();
                        Map<String, Object> item = new HashMap<>();
                        item.put("id", n.elementId());
                        item.put("label", label);
                        item.put("props", new HashMap<>(n.asMap()));
                        list.add(item);
                    });
        }
        data.put("total", total);
        data.put("list", list);
        data.put("subject", ownSubject);
        return Result.ok(data);
    }

    private void checkProjectEndpoints(Session session, String source, String target) {
        String subject = teacherSubject();
        if (subject == null) return;
        long allowed = session.run("MATCH (a), (b) WHERE elementId(a) = $s AND elementId(b) = $t "
                        + "AND any(l IN labels(a) WHERE l IN ['Concept','QuestionType','ThinkingPath','Misconception']) "
                        + "AND any(l IN labels(b) WHERE l IN ['Concept','QuestionType','ThinkingPath','Misconception']) "
                        + "AND a.subject = $subject AND b.subject = $subject RETURN count(*) AS c",
                Values.parameters("s", source, "t", target, "subject", subject)).single().get("c").asLong();
        if (allowed != 1) throw new SecurityException("只能关联本人学科的项目知识节点，本体为只读");
    }

    @PostMapping("/edge")
    public Result<Map<String, Object>> createEdge(@RequestBody Map<String, Object> body) {
        String source = String.valueOf(body.get("source"));
        String target = String.valueOf(body.get("target"));
        String type = String.valueOf(body.get("type"));
        @SuppressWarnings("unchecked")
        Map<String, Object> props = (Map<String, Object>) body.getOrDefault("props", new HashMap<>());
        if (!type.matches(REL_TYPES)) return Result.error("不支持的关系类型: " + type);
        try (Session session = driver.session()) {
            checkProjectEndpoints(session, source, target);
            Relationship rel = session.run("MATCH (a), (b) WHERE elementId(a) = $s AND elementId(b) = $t "
                                    + "CREATE (a)-[r:" + type + "]->(b) SET r += $props RETURN r",
                            Values.parameters("s", source, "t", target, "props", props))
                    .single().get("r").asRelationship();
            Map<String, Object> item = new HashMap<>();
            item.put("id", rel.elementId());
            item.put("type", rel.type());
            item.put("source", rel.startNodeElementId());
            item.put("target", rel.endNodeElementId());
            return Result.ok(item);
        }
    }

    @DeleteMapping("/edge/{elementId}")
    public Result<Void> deleteEdge(@PathVariable("elementId") String elementId) {
        String subject = teacherSubject();
        try (Session session = driver.session()) {
            if (subject != null) {
                long allowed = session.run("MATCH (a)-[r]->(b) WHERE elementId(r) = $eid "
                                + "AND a.subject = $subject AND b.subject = $subject "
                                + "AND any(l IN labels(a) WHERE l IN ['Concept','QuestionType','ThinkingPath','Misconception']) "
                                + "AND any(l IN labels(b) WHERE l IN ['Concept','QuestionType','ThinkingPath','Misconception']) "
                                + "RETURN count(r) AS c",
                        Values.parameters("eid", elementId, "subject", subject)).single().get("c").asLong();
                if (allowed != 1) throw new SecurityException("不能删除其他学科或本体关系");
            }
            session.run("MATCH ()-[r]->() WHERE elementId(r) = $eid DELETE r", Values.parameters("eid", elementId));
        }
        return Result.ok();
    }
}
