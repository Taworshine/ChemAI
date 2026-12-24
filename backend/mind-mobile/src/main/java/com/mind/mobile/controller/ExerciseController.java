package com.mind.mobile.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.mind.common.Result;
import com.mind.knowledge.entity.QuestionBank;
import com.mind.knowledge.mapper.QuestionBankMapper;
import com.mind.system.entity.SysUser;
import com.mind.system.service.SubjectContext;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

/** 移动习题库：列表、录入和删除均按教师学科隔离。 */
@RestController
@RequestMapping("/api/mobile/exercise")
public class ExerciseController {
    private final QuestionBankMapper questionBankMapper;
    private final SubjectContext subjectContext;

    public ExerciseController(QuestionBankMapper questionBankMapper, SubjectContext subjectContext) {
        this.questionBankMapper = questionBankMapper;
        this.subjectContext = subjectContext;
    }

    @GetMapping("/list")
    public Result<List<QuestionBank>> list(@RequestParam(required = false) String subject,
                                           @RequestParam(required = false) String conceptName) {
        QueryWrapper<QuestionBank> qw = new QueryWrapper<QuestionBank>().orderByDesc("id");
        String scope = requireTeacherSubject();
        qw.eq("subject", scope);
        if (conceptName != null && !conceptName.isEmpty()) qw.eq("concept_name", conceptName);
        return Result.ok(questionBankMapper.selectList(qw));
    }

    @PostMapping("/add")
    public Result<QuestionBank> add(@RequestBody QuestionBank q) {
        q.setId(null);
        q.setSubject(requireTeacherSubject());
        if (q.getCreateTime() == null) q.setCreateTime(LocalDateTime.now());
        questionBankMapper.insert(q);
        return Result.ok(q);
    }

    @DeleteMapping("/{id}")
    public Result<?> delete(@PathVariable Long id) {
        String subject = requireTeacherSubject();
        QuestionBank question = questionBankMapper.selectById(id);
        if (question == null) return Result.error("题目不存在");
        if (!Objects.equals(subject, question.getSubject())) return Result.error(403, "不能删除其他学科的题目");
        questionBankMapper.deleteById(id);
        return Result.ok();
    }

    private String requireTeacherSubject() {
        SysUser user = subjectContext.current();
        if (user == null || !"TEACHER".equals(user.getRole())) throw new SecurityException("仅教师可使用移动题库");
        if (user.getSubject() == null || user.getSubject().isBlank()) {
            throw new IllegalStateException("教师账号尚未分配学科，请联系管理员");
        }
        return user.getSubject();
    }
}
