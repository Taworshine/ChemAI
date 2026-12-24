package com.mind.knowledge.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.mind.common.Result;
import com.mind.knowledge.entity.QuestionBank;
import com.mind.knowledge.mapper.QuestionBankMapper;
import com.mind.system.entity.SysUser;
import com.mind.system.service.SubjectContext;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Objects;

/** 题库管理：教师的查询和写操作均受任教学科约束。 */
@RestController
@RequestMapping("/api/question")
public class QuestionBankController {
    private final QuestionBankMapper questionBankMapper;
    private final SubjectContext subjectContext;

    public QuestionBankController(QuestionBankMapper questionBankMapper, SubjectContext subjectContext) {
        this.questionBankMapper = questionBankMapper;
        this.subjectContext = subjectContext;
    }

    @GetMapping("/list")
    public Result<List<QuestionBank>> list(@RequestParam(required = false) String subject,
                                           @RequestParam(required = false) String keyword) {
        QueryWrapper<QuestionBank> qw = new QueryWrapper<>();
        SysUser current = subjectContext.current();
        if (isTeacher(current)) qw.eq("subject", requireSubject(current));
        else if (subject != null && !subject.isEmpty()) qw.eq("subject", subject);
        if (keyword != null && !keyword.isEmpty()) {
            qw.and(w -> w.like("content", keyword).or().like("concept_name", keyword));
        }
        qw.notLikeRight("question_type", "综合大题").orderByDesc("id");
        return Result.ok(questionBankMapper.selectList(qw));
    }

    @PostMapping
    public Result<QuestionBank> create(@RequestBody QuestionBank question) {
        SysUser current = subjectContext.current();
        requireCanManage(current);
        question.setId(null);
        if (isTeacher(current)) question.setSubject(requireSubject(current));
        questionBankMapper.insert(question);
        return Result.ok(question);
    }

    @PutMapping("/{id}")
    public Result<Void> update(@PathVariable Long id, @RequestBody QuestionBank question) {
        SysUser current = subjectContext.current();
        QuestionBank existing = requireOwned(id, current);
        question.setId(id);
        if (isTeacher(current)) question.setSubject(existing.getSubject());
        questionBankMapper.updateById(question);
        return Result.ok();
    }

    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        requireOwned(id, subjectContext.current());
        questionBankMapper.deleteById(id);
        return Result.ok();
    }

    private boolean isTeacher(SysUser user) {
        return user != null && "TEACHER".equals(user.getRole());
    }

    private String requireSubject(SysUser user) {
        if (user.getSubject() == null || user.getSubject().isBlank()) {
            throw new IllegalStateException("教师账号尚未分配学科，请联系管理员");
        }
        return user.getSubject();
    }

    private void requireCanManage(SysUser user) {
        if (user == null || (!isTeacher(user) && !"ADMIN".equals(user.getRole()))) {
            throw new SecurityException("仅教师或管理员可管理题库");
        }
        if (isTeacher(user)) requireSubject(user);
    }

    private QuestionBank requireOwned(Long id, SysUser user) {
        requireCanManage(user);
        QuestionBank existing = questionBankMapper.selectById(id);
        if (existing == null) throw new IllegalArgumentException("题目不存在");
        if (isTeacher(user) && !Objects.equals(existing.getSubject(), user.getSubject())) {
            throw new SecurityException("不能管理其他学科的题目");
        }
        return existing;
    }
}
