package com.mind.system.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.mind.common.Result;
import com.mind.system.entity.ClassRoom;
import com.mind.system.entity.SysUser;
import com.mind.system.mapper.UserMapper;
import com.mind.system.service.SubjectContext;
import com.mind.system.service.TeacherClassService;
import org.springframework.web.bind.annotation.*;

import java.util.*;
import java.util.stream.Collectors;

/** 主网页管理员入口：教师学科与任教班级分配。 */
@RestController
@RequestMapping("/api/admin")
public class AdminController {
    private final UserMapper userMapper;
    private final SubjectContext subjectContext;
    private final TeacherClassService teacherClassService;

    public AdminController(UserMapper userMapper, SubjectContext subjectContext, TeacherClassService teacherClassService) {
        this.userMapper = userMapper;
        this.subjectContext = subjectContext;
        this.teacherClassService = teacherClassService;
    }

    @GetMapping("/subjects")
    public Result<List<String>> subjects() {
        if (!subjectContext.isAdmin()) return Result.error(403, "仅管理员可访问");
        return Result.ok(Arrays.asList(SubjectContext.SUBJECTS));
    }

    @GetMapping("/classes")
    public Result<List<ClassRoom>> classes() {
        if (!subjectContext.isAdmin()) return Result.error(403, "仅管理员可访问");
        return Result.ok(teacherClassService.listClasses());
    }

    @GetMapping("/teachers")
    public Result<List<Map<String, Object>>> teachers() {
        if (!subjectContext.isAdmin()) return Result.error(403, "仅管理员可访问");
        List<SysUser> users = userMapper.selectList(new QueryWrapper<SysUser>().eq("role", "TEACHER").orderByAsc("id"));
        teacherClassService.enrich(users);
        return Result.ok(users.stream().map(u -> {
            Map<String, Object> m = new HashMap<>();
            m.put("id", u.getId()); m.put("username", u.getUsername()); m.put("realName", u.getRealName());
            m.put("className", u.getClassName()); m.put("classIds", u.getClassIds());
            m.put("classNames", u.getClassNames()); m.put("subject", u.getSubject());
            return m;
        }).collect(Collectors.toList()));
    }

    @PutMapping("/teachers/{id}/subject")
    public Result<?> assignSubject(@PathVariable Long id, @RequestBody Map<String, String> body) {
        if (!subjectContext.isAdmin()) return Result.error(403, "仅管理员可访问");
        SysUser teacher = userMapper.selectById(id);
        if (teacher == null || !"TEACHER".equals(teacher.getRole())) return Result.error(404, "教师不存在");
        String subject = body.get("subject");
        if (subject == null || !Arrays.asList(SubjectContext.SUBJECTS).contains(subject)) return Result.error("请选择有效的学科");
        SysUser update = new SysUser(); update.setId(id); update.setSubject(subject);
        userMapper.updateById(update);
        return Result.ok();
    }

    @PutMapping("/teachers/{id}/classes")
    public Result<?> assignClasses(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        if (!subjectContext.isAdmin()) return Result.error(403, "仅管理员可访问");
        SysUser teacher = userMapper.selectById(id);
        if (teacher == null || !"TEACHER".equals(teacher.getRole())) return Result.error(404, "教师不存在");
        teacherClassService.replaceClasses(id, body.get("classIds"));
        List<Long> ids = teacherClassService.classIds(id);
        String names = teacherClassService.listClasses().stream().filter(c -> ids.contains(c.getId()))
                .map(ClassRoom::getName).collect(Collectors.joining("、"));
        SysUser update = new SysUser(); update.setId(id); update.setClassName(names);
        userMapper.updateById(update);
        return Result.ok();
    }
}
