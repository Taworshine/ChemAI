package com.mind.mobile.controller;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.mind.common.Result;
import com.mind.mobile.entity.MobileMeeting;
import com.mind.mobile.entity.MobileMeetingMember;
import com.mind.mobile.mapper.MobileMeetingMapper;
import com.mind.mobile.mapper.MobileMeetingMemberMapper;
import com.mind.system.entity.ClassRoom;
import com.mind.system.entity.SysUser;
import com.mind.system.mapper.UserMapper;
import com.mind.system.service.TeacherClassService;
import com.mind.mobile.service.MobileSummaryService;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/** 会议创建、邀请、加入和详情均执行班级／学科参与权限校验。 */
@RestController
@RequestMapping("/api/mobile/meeting")
public class MeetingController {
    private final MobileMeetingMapper meetingMapper;
    private final MobileMeetingMemberMapper memberMapper;
    private final UserMapper userMapper;
    private final TeacherClassService teacherClassService;
    private final MobileSummaryService summaryService;

    public MeetingController(MobileMeetingMapper meetingMapper, MobileMeetingMemberMapper memberMapper,
                             UserMapper userMapper, TeacherClassService teacherClassService,
                             MobileSummaryService summaryService) {
        this.meetingMapper = meetingMapper;
        this.memberMapper = memberMapper;
        this.userMapper = userMapper;
        this.teacherClassService = teacherClassService;
        this.summaryService = summaryService;
    }

    @GetMapping("/options")
    public Result<Map<String, Object>> options() {
        SysUser teacher = requireTeacher();
        Map<String, Object> data = new HashMap<>();
        data.put("subject", teacher.getSubject());
        data.put("classes", teacherClassService.classesForTeacher(teacher.getId()));
        return Result.ok(data);
    }

    @PostMapping("/create")
    public Result<Map<String, Object>> create(@RequestBody Map<String, Object> body) {
        SysUser creator = requireTeacher();
        String title = String.valueOf(body.getOrDefault("title", "")).trim();
        if (title.isEmpty() || title.length() > 200) return Result.error("会议主题须为 1~200 个字符");
        String meetingType = String.valueOf(body.getOrDefault("meetingType", "SUBJECT")).trim().toUpperCase(Locale.ROOT);
        if (!Set.of("CLASS", "SUBJECT").contains(meetingType)) return Result.error("会议类型仅支持班级教研或学科教研");
        Long classId = null;
        if ("CLASS".equals(meetingType)) {
            try { classId = Long.valueOf(String.valueOf(body.get("classId"))); }
            catch (NumberFormatException e) { return Result.error("请选择班级教研会对应班级"); }
            if (!teacherClassService.teachesClass(creator.getId(), classId)) return Result.error(403, "不能发起自己不任教的班级会议");
        }

        MobileMeeting meeting = new MobileMeeting();
        meeting.setTitle(title);
        meeting.setSubject(creator.getSubject());
        meeting.setMeetingType(meetingType);
        meeting.setClassId(classId);
        meeting.setAgenda(String.valueOf(body.getOrDefault("agenda", "LESSON_REVIEW")));
        meeting.setHostId(creator.getId());
        meeting.setStatus(0); meeting.setLocked(0); meeting.setMeetingNo(genMeetingNo());

        List<SysUser> invitees = new ArrayList<>();
        Object rawIds = body.get("memberIds");
        if (rawIds instanceof Collection<?> values) {
            Set<Long> ids = new LinkedHashSet<>();
            for (Object value : values) {
                try { ids.add(Long.valueOf(String.valueOf(value))); }
                catch (NumberFormatException e) { return Result.error("参会教师编号不正确"); }
            }
            for (Long id : ids) {
                if (id.equals(creator.getId())) continue;
                SysUser invitee = userMapper.selectById(id);
                if (invitee == null || !"TEACHER".equals(invitee.getRole()) || !"APPROVED".equals(invitee.getApprovalStatus())) {
                    return Result.error("邀请列表中包含不可参会的教师，请刷新后重试");
                }
                if (!canAttend(invitee, meeting)) return Result.error(403, "教师“" + invitee.getRealName() + "”不符合本会议参与范围");
                invitees.add(invitee);
            }
        }
        meetingMapper.insert(meeting);
        addMember(meeting.getId(), creator.getId(), "HOST");
        for (SysUser invitee : invitees) addMember(meeting.getId(), invitee.getId(), "MEMBER");
        Map<String, Object> data = new HashMap<>();
        data.put("meeting", meeting); data.put("members", memberList(meeting.getId()));
        return Result.ok(data);
    }

    @PostMapping("/join")
    public Result<Map<String, Object>> join(@RequestBody Map<String, String> body) {
        SysUser joiner = requireTeacher();
        MobileMeeting meeting = meetingMapper.selectOne(new QueryWrapper<MobileMeeting>().eq("meeting_no", body.get("meetingNo")));
        if (meeting == null) return Result.error(400, "会议号不存在");
        if (!canAttend(joiner, meeting)) return Result.error(403, "仅同班任课教师或同学科教师可参加该会议");
        if (meeting.getLocked() != null && meeting.getLocked() == 1) return Result.error(403, "会议已锁定，无法加入");
        if (meeting.getStatus() == 2 || meeting.getStatus() == 3) return Result.error(400, "会议已结束");
        MobileMeetingMember exist = memberMapper.selectOne(new QueryWrapper<MobileMeetingMember>()
                .eq("meeting_id", meeting.getId()).eq("user_id", joiner.getId()));
        if (exist == null) addMember(meeting.getId(), joiner.getId(), "MEMBER");
        else { exist.setOnline(1); memberMapper.updateById(exist); }
        Map<String, Object> data = new HashMap<>();
        data.put("meeting", meeting); data.put("members", memberList(meeting.getId()));
        return Result.ok(data);
    }

    @GetMapping("/list")
    public Result<List<Map<String, Object>>> list(@RequestParam(defaultValue = "host") String tab) {
        SysUser teacher = requireTeacher();
        List<MobileMeetingMember> memberships = memberMapper.selectList(new QueryWrapper<MobileMeetingMember>().eq("user_id", teacher.getId()));
        Set<Long> ids = memberships.stream().map(MobileMeetingMember::getMeetingId).collect(Collectors.toSet());
        if (ids.isEmpty()) return Result.ok(new ArrayList<>());
        QueryWrapper<MobileMeeting> qw = new QueryWrapper<MobileMeeting>().in("id", ids).orderByDesc("id");
        if ("host".equals(tab)) qw.eq("host_id", teacher.getId()).in("status", 0, 1);
        else if ("member".equals(tab)) qw.ne("host_id", teacher.getId()).in("status", 0, 1);
        else qw.eq("status", 2);
        List<Map<String, Object>> list = meetingMapper.selectList(qw).stream()
                .filter(m -> canAttend(teacher, m)).map(m -> {
                    Map<String, Object> item = new HashMap<>(); item.put("meeting", m); item.put("members", memberList(m.getId())); return item;
                }).collect(Collectors.toList());
        return Result.ok(list);
    }

    @GetMapping("/{id}")
    public Result<Map<String, Object>> status(@PathVariable Long id) {
        SysUser teacher = requireTeacher();
        MobileMeeting meeting = meetingMapper.selectById(id);
        if (meeting == null) return Result.error(400, "会议不存在");
        Long memberCount = memberMapper.selectCount(new QueryWrapper<MobileMeetingMember>().eq("meeting_id", id).eq("user_id", teacher.getId()));
        if ((memberCount == null || memberCount == 0) || !canAttend(teacher, meeting)) return Result.error(403, "你不在本会议的参与范围内");
        Map<String, Object> data = new HashMap<>();
        data.put("meeting", meeting); data.put("members", memberList(id)); data.put("isHost", meeting.getHostId().equals(teacher.getId()));
        return Result.ok(data);
    }

    @PostMapping("/{id}/control")
    @Transactional
    public Result<Void> control(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        MobileMeeting meeting = checkHost(id);
        String action = String.valueOf(body.get("action"));
        switch (action) {
            case "start" -> { meeting.setStatus(1); meeting.setStartTime(LocalDateTime.now()); }
            case "close" -> {
                if (meeting.getStatus() != null && meeting.getStatus() == 2) {
                    return Result.error(400, "会议已结束，请勿重复操作");
                }
                meeting.setStatus(2); meeting.setEndTime(LocalDateTime.now());
                memberMapper.update(null, new UpdateWrapper<MobileMeetingMember>().eq("meeting_id", id).set("online", 0));
            }
            case "lock" -> meeting.setLocked(1);
            case "unlock" -> meeting.setLocked(0);
            case "switchDoc" -> meeting.setCurrentDocId(body.get("docId") == null ? null : Long.valueOf(String.valueOf(body.get("docId"))));
            default -> { return Result.error(400, "不支持的操作：" + action); }
        }
        meetingMapper.updateById(meeting);
        // 结束会议与纪要落库处于同一事务，避免会议已结束但纪要缺失。
        if ("close".equals(action)) summaryService.generate(id);
        return Result.ok();
    }

    @PostMapping("/{id}/kick")
    public Result<Void> kick(@PathVariable Long id, @RequestBody Map<String, Long> body) {
        MobileMeeting meeting = checkHost(id);
        Long userId = body.get("userId");
        if (userId == null) return Result.error(400, "缺少 userId");
        if (meeting.getHostId().equals(userId)) return Result.error(403, "不能移出主持人自己");
        memberMapper.delete(new QueryWrapper<MobileMeetingMember>().eq("meeting_id", id).eq("user_id", userId));
        return Result.ok();
    }

    @GetMapping("/teachers")
    public Result<List<Map<String, Object>>> teachers(@RequestParam(defaultValue = "SUBJECT") String meetingType,
                                                       @RequestParam(required = false) Long classId) {
        SysUser current = requireTeacher();
        MobileMeeting scope = new MobileMeeting();
        scope.setMeetingType(meetingType.toUpperCase(Locale.ROOT)); scope.setClassId(classId); scope.setSubject(current.getSubject());
        if ("CLASS".equals(scope.getMeetingType()) && !teacherClassService.teachesClass(current.getId(), classId)) {
            return Result.error(403, "不能查看其他班级的任课教师");
        }
        List<SysUser> teachers = userMapper.selectList(new QueryWrapper<SysUser>().eq("role", "TEACHER").eq("approval_status", "APPROVED"));
        List<Map<String, Object>> result = teachers.stream().filter(u -> !u.getId().equals(current.getId()) && canAttend(u, scope)).map(u -> {
            teacherClassService.enrich(u);
            Map<String, Object> item = new HashMap<>();
            item.put("userId", u.getId()); item.put("realName", u.getRealName()); item.put("username", u.getUsername());
            item.put("subject", u.getSubject()); item.put("classNames", u.getClassNames());
            return item;
        }).collect(Collectors.toList());
        return Result.ok(result);
    }

    private SysUser requireTeacher() {
        SysUser user = userMapper.selectById(StpUtil.getLoginIdAsLong());
        if (user == null || !"TEACHER".equals(user.getRole())) throw new SecurityException("仅教师可参加教研会议");
        if (user.getSubject() == null || user.getSubject().isBlank()) throw new IllegalStateException("教师尚未分配任教学科");
        return user;
    }

    private boolean canAttend(SysUser teacher, MobileMeeting meeting) {
        if (teacher == null || !"TEACHER".equals(teacher.getRole())) return false;
        if ("CLASS".equals(meeting.getMeetingType())) return teacherClassService.teachesClass(teacher.getId(), meeting.getClassId());
        return teacher.getSubject() != null && teacher.getSubject().equals(meeting.getSubject());
    }

    private void addMember(Long meetingId, Long userId, String role) {
        MobileMeetingMember member = new MobileMeetingMember();
        member.setMeetingId(meetingId); member.setUserId(userId); member.setRole(role); member.setOnline(1);
        memberMapper.insert(member);
    }

    private List<Map<String, Object>> memberList(Long meetingId) {
        return memberMapper.selectList(new QueryWrapper<MobileMeetingMember>().eq("meeting_id", meetingId)).stream().map(m -> {
            Map<String, Object> item = new HashMap<>();
            SysUser user = userMapper.selectById(m.getUserId()); teacherClassService.enrich(user);
            item.put("userId", m.getUserId()); item.put("role", m.getRole()); item.put("online", m.getOnline());
            item.put("realName", user == null ? "已注销用户" : user.getRealName());
            item.put("subject", user == null ? null : user.getSubject()); item.put("classNames", user == null ? null : user.getClassNames());
            return item;
        }).collect(Collectors.toList());
    }

    private MobileMeeting checkHost(Long id) {
        MobileMeeting meeting = meetingMapper.selectById(id);
        if (meeting == null) throw new IllegalArgumentException("会议不存在");
        if (!meeting.getHostId().equals(StpUtil.getLoginIdAsLong())) throw new SecurityException("仅主持人可操作");
        return meeting;
    }

    private String genMeetingNo() {
        Random random = new Random(); String no;
        do { no = String.format("%06d", random.nextInt(1000000)); }
        while (meetingMapper.selectCount(new QueryWrapper<MobileMeeting>().eq("meeting_no", no)) > 0);
        return no;
    }
}
