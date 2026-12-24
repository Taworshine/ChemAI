package com.mind.analysis.controller;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mind.analysis.entity.PracticeRecord;
import com.mind.analysis.entity.StudentProfile;
import com.mind.analysis.mapper.PracticeRecordMapper;
import com.mind.analysis.mapper.StudentProfileMapper;
import com.mind.analysis.service.LearningMasteryService;
import com.mind.common.Result;
import com.mind.system.entity.SysUser;
import com.mind.system.mapper.UserMapper;
import org.springframework.web.bind.annotation.*;

import java.util.*;
import java.util.stream.Collectors;

/** 学情分析：班级概念掌握度热力图 / 个体学情画像 / 学生列表。 */
@RestController
@RequestMapping("/api/analysis")
public class AnalysisController {

    private final StudentProfileMapper profileMapper;
    private final PracticeRecordMapper practiceRecordMapper;
    private final UserMapper userMapper;
    private final LearningMasteryService masteryService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public AnalysisController(StudentProfileMapper profileMapper,
                              PracticeRecordMapper practiceRecordMapper,
                              UserMapper userMapper,
                              LearningMasteryService masteryService) {
        this.profileMapper = profileMapper;
        this.practiceRecordMapper = practiceRecordMapper;
        this.userMapper = userMapper;
        this.masteryService = masteryService;
    }

    /** 班级学生列表（含姓名学号）。 */
    @GetMapping("/students")
    public Result<List<Map<String, Object>>> students() {
        List<SysUser> users = userMapper.selectList(new QueryWrapper<SysUser>().eq("role", "STUDENT"));
        List<Map<String, Object>> list = users.stream().map(u -> {
            Map<String, Object> m = new HashMap<>();
            m.put("studentId", u.getId());
            m.put("username", u.getUsername());
            m.put("realName", u.getRealName());
            m.put("className", u.getClassName());
            return m;
        }).collect(Collectors.toList());
        return Result.ok(list);
    }

    /** 班级知识点热力图：综合全部正确率与最近 5 次表现，未练习的概念留空而非误判为 0 分。 */
    @GetMapping("/class/heatmap")
    public Result<Map<String, Object>> heatmap() {
        List<SysUser> students = userMapper.selectList(new QueryWrapper<SysUser>().eq("role", "STUDENT"));
        Map<Long, Map<String, Map<String, Object>>> mastery = masteryService.calculate(
                practiceRecordMapper.selectList(null), profileMapper.selectList(null));
        Set<String> conceptSet = new LinkedHashSet<>();
        mastery.values().forEach(concepts -> conceptSet.addAll(concepts.keySet()));
        List<String> concepts = new ArrayList<>(conceptSet);
        List<String> names = new ArrayList<>();
        List<Long> ids = new ArrayList<>();
        List<Object> flat = new ArrayList<>();
        for (int i = 0; i < students.size(); i++) {
            SysUser student = students.get(i);
            names.add(student.getRealName() + "(" + student.getUsername() + ")");
            ids.add(student.getId());
            Map<String, Map<String, Object>> studentMastery = mastery.getOrDefault(student.getId(), Map.of());
            for (int j = 0; j < concepts.size(); j++) {
                Map<String, Object> value = studentMastery.get(concepts.get(j));
                if (value == null) {
                    flat.add(Arrays.asList(j, i, null, 0, 0, "NONE"));
                } else {
                    flat.add(Arrays.asList(j, i, value.get("mastery"), value.get("attempts"),
                            value.get("correct"), value.get("source")));
                }
            }
        }
        Map<String, Object> data = new HashMap<>();
        data.put("students", names);
        data.put("concepts", concepts);
        data.put("studentIds", ids);
        data.put("data", flat);
        return Result.ok(data);
    }

    /** 个体学情画像：返回掌握度及练习次数，供首页、学情报告和图谱任务使用。 */
    @GetMapping("/student/{id}/profile")
    public Result<Map<String, Object>> profile(@PathVariable("id") Long id) {
        List<StudentProfile> profiles = profileMapper.selectList(
                new QueryWrapper<StudentProfile>().eq("student_id", id).orderByDesc("update_time"));
        List<PracticeRecord> records = practiceRecordMapper.selectList(
                new QueryWrapper<PracticeRecord>().eq("student_id", id).orderByAsc("id"));
        Map<String, Map<String, Object>> conceptStats = masteryService.calculate(records, profiles)
                .getOrDefault(id, Map.of());
        Map<String, Object> mastery = new LinkedHashMap<>();
        conceptStats.forEach((concept, value) -> mastery.put(concept, value.get("mastery")));
        List<Map<String, Object>> footprints = new ArrayList<>();
        for (StudentProfile p : profiles) {
            if (p.getFootprint() == null) continue;
            Map<String, Object> item = new HashMap<>();
            item.put("id", p.getId());
            item.put("subject", p.getSubject());
            item.put("footprint", p.getFootprint());
            item.put("comment", p.getComment());
            item.put("updateTime", p.getUpdateTime());
            footprints.add(item);
        }
        Map<String, Object> data = new HashMap<>();
        try {
            data.put("conceptMastery", objectMapper.writeValueAsString(mastery));
        } catch (Exception e) {
            data.put("conceptMastery", "{}");
        }
        data.put("conceptStats", conceptStats);
        data.put("footprints", footprints);
        return Result.ok(data);
    }

    /** 修改某条足迹的学习笔记（仅本人可修改）。 */
    @PutMapping("/profile/{id}/comment")
    public Result<Void> updateComment(@PathVariable("id") Long id, @RequestBody Map<String, String> body) {
        StudentProfile p = profileMapper.selectById(id);
        if (p == null) return Result.error("足迹不存在");
        if (!Objects.equals(p.getStudentId(), StpUtil.getLoginIdAsLong())) return Result.error("无权限修改他人足迹");
        String comment = body.get("comment");
        if (comment != null) {
            comment = comment.trim();
            if (comment.length() > 1000) comment = comment.substring(0, 1000);
        }
        profileMapper.update(null, new UpdateWrapper<StudentProfile>().eq("id", id).set("comment", comment));
        return Result.ok();
    }

    /** 新增一条足迹（学生自定义）。 */
    @PostMapping("/profile")
    public Result<Map<String, Object>> createProfile(@RequestBody Map<String, String> body) {
        String subject = body.get("subject");
        String footprint = body.get("footprint");
        String comment = body.get("comment");
        if (footprint == null || footprint.trim().isEmpty()) return Result.error("知识点名称不能为空");
        footprint = footprint.trim();
        if (footprint.length() > 255) footprint = footprint.substring(0, 255);
        if (subject != null) {
            subject = subject.trim();
            if (subject.length() > 20) subject = subject.substring(0, 20);
        }
        if (comment != null) {
            comment = comment.trim();
            if (comment.length() > 1000) comment = comment.substring(0, 1000);
        }
        StudentProfile p = new StudentProfile();
        p.setStudentId(StpUtil.getLoginIdAsLong());
        p.setSubject(subject);
        p.setFootprint(footprint);
        p.setComment(comment);
        profileMapper.insert(p);
        Map<String, Object> data = new HashMap<>();
        data.put("id", p.getId());
        return Result.ok(data);
    }

    /** 删除某条足迹（仅本人可删除）。 */
    @DeleteMapping("/profile/{id}")
    public Result<Void> deleteProfile(@PathVariable("id") Long id) {
        StudentProfile p = profileMapper.selectById(id);
        if (p == null) return Result.error("足迹不存在");
        if (!Objects.equals(p.getStudentId(), StpUtil.getLoginIdAsLong())) return Result.error("无权限删除他人足迹");
        profileMapper.deleteById(id);
        return Result.ok();
    }
}
