package com.mind.system.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.mind.system.entity.ClassRoom;
import com.mind.system.entity.SysUser;
import com.mind.system.entity.TeacherClass;
import com.mind.system.mapper.ClassRoomMapper;
import com.mind.system.mapper.TeacherClassMapper;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

/** 教师任教班级：注册、后台维护及会议权限共用同一套关系数据。 */
@Service
public class TeacherClassService {
    private final ClassRoomMapper classRoomMapper;
    private final TeacherClassMapper teacherClassMapper;

    public TeacherClassService(ClassRoomMapper classRoomMapper, TeacherClassMapper teacherClassMapper) {
        this.classRoomMapper = classRoomMapper;
        this.teacherClassMapper = teacherClassMapper;
    }

    public List<ClassRoom> listClasses() {
        return classRoomMapper.selectList(new QueryWrapper<ClassRoom>().orderByAsc("name").orderByAsc("id"));
    }

    public List<ClassRoom> classesForTeacher(Long teacherId) {
        List<Long> ids = classIds(teacherId);
        if (ids.isEmpty()) return new ArrayList<>();
        return classRoomMapper.selectList(new QueryWrapper<ClassRoom>().in("id", ids).orderByAsc("name"));
    }

    public List<Long> classIds(Long teacherId) {
        return teacherClassMapper.selectList(new QueryWrapper<TeacherClass>().eq("teacher_id", teacherId))
                .stream().map(TeacherClass::getClassId).collect(Collectors.toList());
    }

    public boolean teachesClass(Long teacherId, Long classId) {
        if (teacherId == null || classId == null) return false;
        Long count = teacherClassMapper.selectCount(new QueryWrapper<TeacherClass>()
                .eq("teacher_id", teacherId).eq("class_id", classId));
        return count != null && count > 0;
    }

    /** 将前端传入的 ID 列表规范化并验证，杜绝不存在或重复的班级。 */
    public List<Long> normalizeClassIds(Object raw) {
        if (!(raw instanceof Collection<?> values) || values.isEmpty()) {
            throw new IllegalArgumentException("教师至少选择一个任教班级");
        }
        LinkedHashSet<Long> ids = new LinkedHashSet<>();
        for (Object value : values) {
            try {
                ids.add(Long.valueOf(String.valueOf(value)));
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("任教班级编号不正确");
            }
        }
        if (ids.size() > 30) throw new IllegalArgumentException("单个教师最多选择 30 个任教班级");
        Long count = classRoomMapper.selectCount(new QueryWrapper<ClassRoom>().in("id", ids));
        if (count == null || count != ids.size()) throw new IllegalArgumentException("所选班级不存在，请刷新后重新选择");
        return new ArrayList<>(ids);
    }

    public void replaceClasses(Long teacherId, Object raw) {
        List<Long> ids = normalizeClassIds(raw);
        teacherClassMapper.delete(new QueryWrapper<TeacherClass>().eq("teacher_id", teacherId));
        for (Long classId : ids) {
            TeacherClass relation = new TeacherClass();
            relation.setTeacherId(teacherId);
            relation.setClassId(classId);
            teacherClassMapper.insert(relation);
        }
    }

    public void clearClasses(Long teacherId) {
        teacherClassMapper.delete(new QueryWrapper<TeacherClass>().eq("teacher_id", teacherId));
    }

    public void enrich(SysUser user) {
        if (user == null || !"TEACHER".equals(user.getRole())) return;
        List<ClassRoom> classes = classesForTeacher(user.getId());
        user.setClassIds(classes.stream().map(ClassRoom::getId).collect(Collectors.toList()));
        user.setClassNames(classes.stream().map(ClassRoom::getName).collect(Collectors.toList()));
        user.setClassName(String.join("、", user.getClassNames()));
    }

    public void enrich(List<SysUser> users) {
        if (users != null) users.forEach(this::enrich);
    }
}
