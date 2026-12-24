package com.mind.admin;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.mind.common.Result;
import com.mind.system.entity.ClassRoom;
import com.mind.system.entity.SysUser;
import com.mind.system.entity.TeacherClass;
import com.mind.system.mapper.ClassRoomMapper;
import com.mind.system.mapper.TeacherClassMapper;
import com.mind.system.mapper.UserMapper;
import com.mind.system.service.TeacherClassService;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** 独立后台班级管理。 */
@RestController
@RequestMapping("/api/dbadmin/classes")
public class AdminClassController {
    private final ClassRoomMapper classRoomMapper;
    private final TeacherClassMapper teacherClassMapper;
    private final UserMapper userMapper;
    private final TeacherClassService teacherClassService;

    public AdminClassController(ClassRoomMapper classRoomMapper, TeacherClassMapper teacherClassMapper,
                                UserMapper userMapper, TeacherClassService teacherClassService) {
        this.classRoomMapper = classRoomMapper;
        this.teacherClassMapper = teacherClassMapper;
        this.userMapper = userMapper;
        this.teacherClassService = teacherClassService;
    }

    private Result<?> deny() {
        SysUser user = StpUtil.isLogin() ? userMapper.selectById(StpUtil.getLoginIdAsLong()) : null;
        return user == null || !"ADMIN".equals(user.getRole()) ? Result.error(403, "仅管理员可管理班级") : null;
    }

    @GetMapping
    public Result<List<ClassRoom>> list() {
        Result<?> deny = deny();
        if (deny != null) return Result.error(deny.getCode(), deny.getMsg());
        return Result.ok(teacherClassService.listClasses());
    }

    @PostMapping
    public Result<?> create(@RequestBody Map<String, String> body) {
        Result<?> deny = deny();
        if (deny != null) return Result.error(deny.getCode(), deny.getMsg());
        String name = body.getOrDefault("name", "").trim();
        if (name.isEmpty() || name.length() > 100) return Result.error("班级名称须为 1~100 个字符");
        if (classRoomMapper.selectCount(new QueryWrapper<ClassRoom>().eq("name", name)) > 0) return Result.error("班级已存在");
        ClassRoom room = new ClassRoom();
        room.setName(name);
        classRoomMapper.insert(room);
        return Result.ok(room);
    }

    @PutMapping("/{id}")
    public Result<?> rename(@PathVariable Long id, @RequestBody Map<String, String> body) {
        Result<?> deny = deny();
        if (deny != null) return Result.error(deny.getCode(), deny.getMsg());
        String name = body.getOrDefault("name", "").trim();
        if (name.isEmpty() || name.length() > 100) return Result.error("班级名称须为 1~100 个字符");
        Long duplicate = classRoomMapper.selectCount(new QueryWrapper<ClassRoom>().eq("name", name).ne("id", id));
        if (duplicate != null && duplicate > 0) return Result.error("班级名称已存在");
        ClassRoom existing = classRoomMapper.selectById(id);
        if (existing == null) return Result.error("班级不存在");
        ClassRoom room = new ClassRoom();
        room.setId(id);
        room.setName(name);
        classRoomMapper.updateById(room);
        List<Long> teacherIds = teacherClassMapper.selectList(new QueryWrapper<TeacherClass>().eq("class_id", id))
                .stream().map(TeacherClass::getTeacherId).distinct().toList();
        if (!teacherIds.isEmpty()) {
            userMapper.selectBatchIds(teacherIds).forEach(teacher -> {
                teacherClassService.enrich(teacher);
                SysUser update = new SysUser();
                update.setId(teacher.getId());
                update.setClassName(teacher.getClassName());
                userMapper.updateById(update);
            });
        }
        return Result.ok();
    }

    @DeleteMapping("/{id}")
    public Result<?> delete(@PathVariable Long id) {
        Result<?> deny = deny();
        if (deny != null) return Result.error(deny.getCode(), deny.getMsg());
        Long used = teacherClassMapper.selectCount(new QueryWrapper<TeacherClass>().eq("class_id", id));
        if (used != null && used > 0) return Result.error("该班级已分配给教师，请先解除任教关系");
        classRoomMapper.deleteById(id);
        return Result.ok();
    }
}
