package com.mind.mobile.controller;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.mind.common.Result;
import com.mind.mobile.entity.MobileMeeting;
import com.mind.mobile.entity.MobileSummary;
import com.mind.mobile.mapper.MobileMeetingMapper;
import com.mind.mobile.mapper.MobileSummaryMapper;
import com.mind.mobile.service.MobileSummaryService;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** 会议纪要：结束会议时自动生成，也可由主持人手动重新生成、编辑和确认。 */
@RestController
@RequestMapping("/api/mobile/summary")
public class SummaryController {

    private final MobileSummaryMapper summaryMapper;
    private final MobileMeetingMapper meetingMapper;
    private final MobileSummaryService summaryService;

    public SummaryController(MobileSummaryMapper summaryMapper,
                             MobileMeetingMapper meetingMapper,
                             MobileSummaryService summaryService) {
        this.summaryMapper = summaryMapper;
        this.meetingMapper = meetingMapper;
        this.summaryService = summaryService;
    }

    /** 生成（或重新生成）纪要：与结束会议自动调用同一套规则。 */
    @PostMapping("/generate")
    public Result<MobileSummary> generate(@RequestBody Map<String, Long> body) {
        Long meetingId = body.get("meetingId");
        MobileMeeting meeting = meetingMapper.selectById(meetingId);
        if (meeting == null) return Result.error(400, "会议不存在");
        if (!meeting.getHostId().equals(StpUtil.getLoginIdAsLong())) {
            return Result.error(403, "仅主持人可生成纪要");
        }
        return Result.ok(summaryService.generate(meetingId));
    }

    /** 纪要历史（我参加的会议的纪要） */
    @GetMapping("/list")
    public Result<List<MobileSummary>> list() {
        return Result.ok(summaryMapper.selectList(
                new QueryWrapper<MobileSummary>().orderByDesc("id")));
    }

    /** 查看纪要 */
    @GetMapping("/{meetingId}")
    public Result<MobileSummary> get(@PathVariable("meetingId") Long meetingId) {
        return Result.ok(summaryMapper.selectOne(
                new QueryWrapper<MobileSummary>().eq("meeting_id", meetingId)));
    }

    /** 主持人编辑并确认纪要（content 为完整 JSON 字符串） */
    @PostMapping("/confirm")
    public Result<Void> confirm(@RequestBody Map<String, Object> body) {
        Long meetingId = Long.valueOf(String.valueOf(body.get("meetingId")));
        MobileSummary summary = summaryMapper.selectOne(
                new QueryWrapper<MobileSummary>().eq("meeting_id", meetingId));
        if (summary == null) return Result.error(400, "纪要不存在，请先生成");
        MobileMeeting meeting = meetingMapper.selectById(meetingId);
        if (!meeting.getHostId().equals(StpUtil.getLoginIdAsLong())) {
            return Result.error(403, "仅主持人可确认纪要");
        }
        if (body.get("content") != null) summary.setContent(String.valueOf(body.get("content")));
        summary.setAutoGenerate(0);
        summary.setIsConfirmed(1);
        summaryMapper.updateById(summary);
        return Result.ok();
    }
}
