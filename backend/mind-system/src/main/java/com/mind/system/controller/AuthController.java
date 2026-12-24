package com.mind.system.controller;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.mind.common.Result;
import com.mind.system.entity.ClassRoom;
import com.mind.system.entity.SysUser;
import com.mind.system.mapper.UserMapper;
import com.mind.system.service.SubjectContext;
import com.mind.system.service.TeacherClassService;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.stream.Collectors;

/** 认证接口：登录、当前用户信息、班级选项和待审核注册。 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final UserMapper userMapper;
    private final TeacherClassService teacherClassService;

    public AuthController(UserMapper userMapper, TeacherClassService teacherClassService) {
        this.userMapper = userMapper;
        this.teacherClassService = teacherClassService;
    }

    private String sha256(String raw) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(raw.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private boolean validPassword(String password) {
        return password != null && password.length() >= 6 && password.length() <= 18;
    }

    private boolean validSubject(String subject) {
        return subject != null && Arrays.asList(SubjectContext.SUBJECTS).contains(subject);
    }

    @PostMapping("/login")
    public Result<Map<String, Object>> login(@RequestBody Map<String, String> body) {
        String username = body.get("username");
        String password = body.get("password");
        if (!validPassword(password)) return Result.error(401, "用户名或密码错误");
        SysUser user = userMapper.selectOne(new QueryWrapper<SysUser>().eq("username", username));
        if (user == null || user.getPassword() == null || !user.getPassword().equals(sha256(password))) {
            return Result.error(401, "用户名或密码错误");
        }
        String status = user.getApprovalStatus();
        if ("PENDING".equals(status)) return Result.error(403, "账号正在等待管理员审核，暂时不能登录");
        if ("REJECTED".equals(status)) {
            String reason = user.getRejectReason();
            return Result.error(403, "账号审核未通过" + (reason == null || reason.isBlank() ? "，请联系管理员" : "：" + reason));
        }
        StpUtil.login(user.getId());
        teacherClassService.enrich(user);
        Map<String, Object> data = userData(user);
        data.put("token", StpUtil.getTokenValue());
        return Result.ok(data);
    }

    @GetMapping("/info")
    public Result<Map<String, Object>> info() {
        SysUser user = userMapper.selectById(StpUtil.getLoginIdAsLong());
        teacherClassService.enrich(user);
        return Result.ok(userData(user));
    }

    /** 注册页公开读取班级选项，不泄露教师或学生信息。 */
    @GetMapping("/classes")
    public Result<List<ClassRoom>> classes() {
        return Result.ok(teacherClassService.listClasses());
    }

    private Map<String, Object> userData(SysUser user) {
        Map<String, Object> data = new HashMap<>();
        data.put("userId", user.getId());
        data.put("username", user.getUsername());
        data.put("realName", user.getRealName());
        data.put("role", user.getRole());
        data.put("className", user.getClassName());
        data.put("classIds", user.getClassIds());
        data.put("classNames", user.getClassNames());
        data.put("subject", user.getSubject());
        return data;
    }

    @PostMapping("/logout")
    public Result<Void> logout() {
        StpUtil.logout();
        return Result.ok();
    }

    /** 学生和教师自助注册后必须由管理员审核，注册接口不签发登录状态。 */
    @PostMapping("/register")
    @Transactional
    public Result<Map<String, Object>> register(@RequestBody Map<String, Object> body) {
        String username = text(body.get("username"));
        String password = text(body.get("password"));
        String realName = text(body.get("realName"));
        String role = text(body.get("role")).isEmpty() ? "STUDENT" : text(body.get("role")).toUpperCase(Locale.ROOT);
        String className = text(body.get("className"));
        String subject = text(body.get("subject"));

        if (username.length() < 3 || username.length() > 50) return Result.error("用户名需为 3~50 个字符");
        if (!validPassword(password)) return Result.error("密码长度须为 6~18 位");
        if (!"STUDENT".equals(role) && !"TEACHER".equals(role)) return Result.error("注册身份只支持学生或教师");
        if ("TEACHER".equals(role) && !validSubject(subject)) return Result.error("请选择正确的任教学科");
        Long exists = userMapper.selectCount(new QueryWrapper<SysUser>().eq("username", username));
        if (exists != null && exists > 0) return Result.error("该用户名已被注册");

        List<Long> classIds = null;
        if ("TEACHER".equals(role)) {
            classIds = teacherClassService.normalizeClassIds(body.get("classIds"));
            List<Long> selected = classIds;
            className = teacherClassService.listClasses().stream()
                    .filter(c -> selected.contains(c.getId())).map(ClassRoom::getName)
                    .collect(Collectors.joining("、"));
        }

        SysUser user = new SysUser();
        user.setUsername(username);
        user.setPassword(sha256(password));
        user.setRealName(realName.isBlank() ? username : realName);
        user.setRole(role);
        user.setClassName(className.isBlank() ? null : className);
        user.setSubject("TEACHER".equals(role) ? subject : null);
        user.setApprovalStatus("PENDING");
        user.setRejectReason(null);
        userMapper.insert(user);
        if ("TEACHER".equals(role)) teacherClassService.replaceClasses(user.getId(), classIds);

        Map<String, Object> data = new HashMap<>();
        data.put("userId", user.getId());
        data.put("username", user.getUsername());
        data.put("role", user.getRole());
        data.put("approvalStatus", user.getApprovalStatus());
        return Result.ok(data);
    }

    private static String text(Object value) {
        return value == null ? "" : String.valueOf(value).trim();
    }
}
