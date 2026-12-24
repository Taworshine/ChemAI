package com.mind.admin;

import cn.dev33.satoken.stp.StpUtil;
import com.mind.common.Result;
import com.mind.system.entity.SysUser;
import com.mind.system.mapper.UserMapper;
import org.neo4j.driver.Driver;
import org.neo4j.driver.Record;
import org.neo4j.driver.Session;
import org.neo4j.driver.Values;
import org.neo4j.driver.types.Node;
import org.neo4j.driver.types.Relationship;
import org.springframework.web.bind.annotation.*;

import java.util.*;
import java.util.stream.Collectors;

/** 独立后台 Neo4j 管理：仅管理员可操作，标签和关系类型均使用白名单。 */
@RestController
@RequestMapping("/api/dbadmin/neo4j")
public class AdminNeo4jController {
    private static final Set<String> LABELS = new LinkedHashSet<>(Arrays.asList(
            "Entity", "Section", "Concept", "QuestionType", "ThinkingPath", "Misconception"));
    private static final Set<String> RELATION_TYPES = new LinkedHashSet<>(Arrays.asList(
            "HAS_QUESTION_TYPE", "REQUIRES_PATH", "COMMON_MISCONCEPTION", "PREREQUISITE",
            "包含", "属于", "具有", "反应生成", "出自", "前置知识", "相关", "应用于", "实例"));
    private final Driver driver;
    private final UserMapper userMapper;

    public AdminNeo4jController(Driver driver, UserMapper userMapper) {
        this.driver = driver;
        this.userMapper = userMapper;
    }

    private void requireAdmin() {
        SysUser user = StpUtil.isLogin() ? userMapper.selectById(StpUtil.getLoginIdAsLong()) : null;
        if (user == null || !"ADMIN".equals(user.getRole())) throw new SecurityException("仅管理员可管理 Neo4j");
    }

    private String cleanLabel(String label) {
        if (label == null || !LABELS.contains(label)) throw new IllegalArgumentException("不支持的节点标签");
        return label;
    }

    private String cleanRelationType(String type) {
        if (type == null || !RELATION_TYPES.contains(type)) throw new IllegalArgumentException("不支持的关系类型，请选择下拉列表中的类型");
        return type;
    }

    /** 只允许 Neo4j 可序列化的标量和简单字符串列表，避免任意嵌套对象和超大属性。 */
    private Map<String, Object> cleanProps(Map<String, Object> input) {
        if (input == null) return new HashMap<>();
        if (input.size() > 50) throw new IllegalArgumentException("属性数量不能超过 50 个");
        Map<String, Object> props = new LinkedHashMap<>();
        input.forEach((key, value) -> {
            if (key == null || !key.matches("[A-Za-z][A-Za-z0-9_]{0,49}")) {
                throw new IllegalArgumentException("属性名须为 1~50 位字母、数字或下划线，且以字母开头");
            }
            if (value == null) { props.put(key, null); return; }
            if (value instanceof String text) {
                if (text.length() > 5000) throw new IllegalArgumentException("单个文本属性不能超过 5000 个字符");
                props.put(key, text);
            } else if (value instanceof Number || value instanceof Boolean) {
                props.put(key, value);
            } else if (value instanceof Collection<?> values) {
                if (values.size() > 100) throw new IllegalArgumentException("列表属性最多包含 100 项");
                List<String> list = values.stream().map(String::valueOf).peek(v -> {
                    if (v.length() > 200) throw new IllegalArgumentException("列表属性单项不能超过 200 个字符");
                }).collect(Collectors.toList());
                props.put(key, list);
            } else {
                throw new IllegalArgumentException("属性仅支持文本、数字、布尔值或简单列表");
            }
        });
        return props;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> propsOf(Map<String, Object> body) {
        Object props = body.get("props");
        if (props == null) return cleanProps(body);
        if (!(props instanceof Map)) throw new IllegalArgumentException("props 必须是对象");
        return cleanProps((Map<String, Object>) props);
    }

    private Map<String, Object> nodeItem(Node node) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("id", node.elementId());
        item.put("labels", node.labels());
        item.put("props", new LinkedHashMap<>(node.asMap()));
        Object name = node.asMap().get("name");
        if (name == null) name = node.asMap().get("description");
        item.put("name", name == null ? "（未命名）" : String.valueOf(name));
        return item;
    }

    private Map<String, Object> relationItem(Relationship rel, Node source, Node target) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("id", rel.elementId());
        item.put("type", rel.type());
        item.put("source", source.elementId());
        item.put("target", target.elementId());
        item.put("sourceName", nodeItem(source).get("name"));
        item.put("targetName", nodeItem(target).get("name"));
        item.put("props", new LinkedHashMap<>(rel.asMap()));
        return item;
    }

    @GetMapping("/overview")
    public Result<Map<String, Object>> overview() {
        requireAdmin();
        Map<String, Object> data = new LinkedHashMap<>();
        try (Session session = driver.session()) {
            data.put("nodeTotal", session.run("MATCH (n) WHERE any(l IN labels(n) WHERE l IN $labels) RETURN count(n) AS c",
                    Values.parameters("labels", LABELS)).single().get("c").asLong());
            data.put("relationshipTotal", session.run("MATCH (a)-[r]->(b) WHERE any(l IN labels(a) WHERE l IN $labels) "
                    + "AND any(l IN labels(b) WHERE l IN $labels) RETURN count(r) AS c",
                    Values.parameters("labels", LABELS)).single().get("c").asLong());
            Map<String, Long> labelCounts = new LinkedHashMap<>();
            for (String label : LABELS) {
                long count = session.run("MATCH (n:" + label + ") RETURN count(n) AS c").single().get("c").asLong();
                labelCounts.put(label, count);
            }
            data.put("labelCounts", labelCounts);
            data.put("labels", LABELS);
            data.put("relationTypes", RELATION_TYPES);
        }
        return Result.ok(data);
    }

    @GetMapping("/nodes")
    public Result<Map<String, Object>> nodes(@RequestParam(required = false) String label,
                                             @RequestParam(required = false) String keyword,
                                             @RequestParam(required = false) String subject,
                                             @RequestParam(defaultValue = "1") int page,
                                             @RequestParam(defaultValue = "10") int size) {
        requireAdmin();
        if (label != null && !label.isBlank()) cleanLabel(label);
        else label = null;
        keyword = keyword == null || keyword.isBlank() ? null : keyword.trim();
        subject = subject == null || subject.isBlank() ? null : subject.trim();
        page = Math.max(1, page);
        size = Math.max(1, Math.min(size, 100));
        String where = " WHERE any(l IN labels(n) WHERE l IN $labels) "
                + "AND ($label IS NULL OR $label IN labels(n)) "
                + "AND ($subject IS NULL OR coalesce(n.subject, '化学') = $subject) "
                + "AND ($keyword IS NULL OR toLower(coalesce(n.name,'')) CONTAINS toLower($keyword) "
                + "OR toLower(coalesce(n.description,'')) CONTAINS toLower($keyword) "
                + "OR toLower(coalesce(n.type,'')) CONTAINS toLower($keyword)) ";
        Map<String, Object> params = new HashMap<>();
        params.put("labels", LABELS); params.put("label", label); params.put("subject", subject); params.put("keyword", keyword);
        Map<String, Object> data = new LinkedHashMap<>();
        try (Session session = driver.session()) {
            long total = session.run("MATCH (n)" + where + "RETURN count(n) AS c", params).single().get("c").asLong();
            params.put("skip", (page - 1) * size); params.put("limit", size);
            List<Map<String, Object>> list = new ArrayList<>();
            session.run("MATCH (n)" + where + "RETURN n ORDER BY coalesce(n.name, n.description, '') SKIP $skip LIMIT $limit", params)
                    .forEachRemaining(record -> list.add(nodeItem(record.get("n").asNode())));
            data.put("list", list); data.put("total", total); data.put("page", page); data.put("size", size);
        }
        return Result.ok(data);
    }

    @PostMapping("/nodes")
    public Result<Map<String, Object>> createNode(@RequestBody Map<String, Object> body) {
        requireAdmin();
        String label = cleanLabel(String.valueOf(body.get("label")));
        Map<String, Object> props = propsOf(body);
        try (Session session = driver.session()) {
            Node node = session.run("CREATE (n:" + label + " $props) RETURN n", Values.parameters("props", props))
                    .single().get("n").asNode();
            return Result.ok(nodeItem(node));
        }
    }

    @PutMapping("/nodes/{id}")
    public Result<Map<String, Object>> updateNode(@PathVariable String id, @RequestBody Map<String, Object> body) {
        requireAdmin();
        Map<String, Object> props = propsOf(body);
        try (Session session = driver.session()) {
            Record record = session.run("MATCH (n) WHERE elementId(n) = $id "
                            + "AND any(l IN labels(n) WHERE l IN $labels) SET n += $props RETURN n",
                    Values.parameters("id", id, "labels", LABELS, "props", props)).single();
            return Result.ok(nodeItem(record.get("n").asNode()));
        }
    }

    @DeleteMapping("/nodes/{id}")
    public Result<Void> deleteNode(@PathVariable String id) {
        requireAdmin();
        try (Session session = driver.session()) {
            long count = session.run("MATCH (n) WHERE elementId(n) = $id AND any(l IN labels(n) WHERE l IN $labels) "
                    + "DETACH DELETE n RETURN count(n) AS c", Values.parameters("id", id, "labels", LABELS)).single().get("c").asLong();
            if (count != 1) throw new IllegalArgumentException("节点不存在或类型不受支持");
        }
        return Result.ok();
    }

    @GetMapping("/relations")
    public Result<List<Map<String, Object>>> relations(@RequestParam(required = false) String nodeId) {
        requireAdmin();
        String filter = nodeId == null || nodeId.isBlank() ? "" : "AND (elementId(a) = $nodeId OR elementId(b) = $nodeId) ";
        List<Map<String, Object>> list = new ArrayList<>();
        try (Session session = driver.session()) {
            session.run("MATCH (a)-[r]->(b) WHERE any(l IN labels(a) WHERE l IN $labels) "
                            + "AND any(l IN labels(b) WHERE l IN $labels) " + filter
                            + "RETURN r, a, b ORDER BY elementId(r) LIMIT 500",
                    Values.parameters("labels", LABELS, "nodeId", nodeId))
                    .forEachRemaining(record -> list.add(relationItem(record.get("r").asRelationship(),
                            record.get("a").asNode(), record.get("b").asNode())));
        }
        return Result.ok(list);
    }

    @PostMapping("/relations")
    public Result<Map<String, Object>> createRelation(@RequestBody Map<String, Object> body) {
        requireAdmin();
        String source = String.valueOf(body.get("source"));
        String target = String.valueOf(body.get("target"));
        String type = cleanRelationType(String.valueOf(body.get("type")));
        Map<String, Object> props = propsOf(body);
        try (Session session = driver.session()) {
            Record record = session.run("MATCH (a), (b) WHERE elementId(a) = $source AND elementId(b) = $target "
                            + "AND any(l IN labels(a) WHERE l IN $labels) AND any(l IN labels(b) WHERE l IN $labels) "
                            + "CREATE (a)-[r:" + type + "]->(b) SET r += $props RETURN r, a, b",
                    Values.parameters("source", source, "target", target, "labels", LABELS, "props", props)).single();
            return Result.ok(relationItem(record.get("r").asRelationship(), record.get("a").asNode(), record.get("b").asNode()));
        }
    }

    @PutMapping("/relations/{id}")
    public Result<Map<String, Object>> updateRelation(@PathVariable String id, @RequestBody Map<String, Object> body) {
        requireAdmin();
        Map<String, Object> props = propsOf(body);
        try (Session session = driver.session()) {
            Record record = session.run("MATCH (a)-[r]->(b) WHERE elementId(r) = $id "
                            + "AND any(l IN labels(a) WHERE l IN $labels) AND any(l IN labels(b) WHERE l IN $labels) "
                            + "SET r += $props RETURN r, a, b",
                    Values.parameters("id", id, "labels", LABELS, "props", props)).single();
            return Result.ok(relationItem(record.get("r").asRelationship(), record.get("a").asNode(), record.get("b").asNode()));
        }
    }

    @DeleteMapping("/relations/{id}")
    public Result<Void> deleteRelation(@PathVariable String id) {
        requireAdmin();
        try (Session session = driver.session()) {
            long count = session.run("MATCH (a)-[r]->(b) WHERE elementId(r) = $id "
                            + "AND any(l IN labels(a) WHERE l IN $labels) AND any(l IN labels(b) WHERE l IN $labels) "
                            + "DELETE r RETURN count(r) AS c", Values.parameters("id", id, "labels", LABELS)).single().get("c").asLong();
            if (count != 1) throw new IllegalArgumentException("关系不存在或端点类型不受支持");
        }
        return Result.ok();
    }
}
