package com.mind.mobile.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.mind.mobile.entity.MobileAnnotation;
import com.mind.mobile.entity.MobileChatMessage;
import com.mind.mobile.entity.MobileMeeting;
import com.mind.mobile.entity.MobileSummary;
import com.mind.mobile.entity.MobileTask;
import com.mind.mobile.entity.MobileVote;
import com.mind.mobile.mapper.MobileAnnotationMapper;
import com.mind.mobile.mapper.MobileChatMessageMapper;
import com.mind.mobile.mapper.MobileMeetingMapper;
import com.mind.mobile.mapper.MobileSummaryMapper;
import com.mind.mobile.mapper.MobileTaskMapper;
import com.mind.mobile.mapper.MobileVoteMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** 从会议聊天、批注、投票和任务生成会议纪要，供手动生成与结束会议共用。 */
@Service
public class MobileSummaryService {

    private final MobileSummaryMapper summaryMapper;
    private final MobileMeetingMapper meetingMapper;
    private final MobileChatMessageMapper chatMapper;
    private final MobileAnnotationMapper annotationMapper;
    private final MobileVoteMapper voteMapper;
    private final MobileTaskMapper taskMapper;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public MobileSummaryService(MobileSummaryMapper summaryMapper,
                                MobileMeetingMapper meetingMapper,
                                MobileChatMessageMapper chatMapper,
                                MobileAnnotationMapper annotationMapper,
                                MobileVoteMapper voteMapper,
                                MobileTaskMapper taskMapper) {
        this.summaryMapper = summaryMapper;
        this.meetingMapper = meetingMapper;
        this.chatMapper = chatMapper;
        this.annotationMapper = annotationMapper;
        this.voteMapper = voteMapper;
        this.taskMapper = taskMapper;
    }

    @Transactional
    public MobileSummary generate(Long meetingId) {
        MobileMeeting meeting = meetingMapper.selectById(meetingId);
        if (meeting == null) throw new IllegalArgumentException("会议不存在");

        try {
            ObjectNode content = objectMapper.createObjectNode();
            content.put("background", meeting.getSubject() + "教研组会议：" + meeting.getTitle()
                    + "（议程：" + meeting.getAgenda() + "）");

            ArrayNode discussion = content.putArray("discussion");
            List<MobileAnnotation> annotations = annotationMapper.selectList(
                    new QueryWrapper<MobileAnnotation>().eq("meeting_id", meetingId));
            for (MobileAnnotation a : annotations) {
                if ("TEXT".equals(a.getType()) && a.getContent() != null && a.getReplyTo() == null) {
                    discussion.add("批注：" + a.getContent());
                }
            }
            List<MobileChatMessage> chats = chatMapper.selectList(
                    new QueryWrapper<MobileChatMessage>().eq("meeting_id", meetingId));
            for (MobileChatMessage m : chats) {
                if (m.getContent() != null && m.getContent().length() >= 10) {
                    discussion.add("讨论：" + m.getContent());
                }
            }

            ArrayNode decisions = content.putArray("decisions");
            List<MobileVote> votes = voteMapper.selectList(
                    new QueryWrapper<MobileVote>().eq("meeting_id", meetingId));
            for (MobileVote v : votes) {
                if (v.getStatus() != null && v.getStatus() == 1) {
                    decisions.add("投票《 " + v.getTitle() + " 》已结束");
                }
            }

            ArrayNode tasks = content.putArray("tasks");
            List<MobileTask> taskList = taskMapper.selectList(
                    new QueryWrapper<MobileTask>().eq("meeting_id", meetingId));
            for (MobileTask t : taskList) {
                tasks.add(t.getTitle() + "（负责人ID：" + t.getAssigneeId()
                        + (t.getDeadline() != null ? "，截止：" + t.getDeadline() : "") + "）");
            }

            MobileSummary summary = summaryMapper.selectOne(
                    new QueryWrapper<MobileSummary>().eq("meeting_id", meetingId));
            if (summary == null) {
                summary = new MobileSummary();
                summary.setMeetingId(meetingId);
                summary.setAutoGenerate(1);
                summary.setIsConfirmed(0);
            }
            summary.setContent(objectMapper.writeValueAsString(content));
            if (summary.getId() == null) summaryMapper.insert(summary);
            else {
                summary.setIsConfirmed(0);
                summaryMapper.updateById(summary);
            }
            return summary;
        } catch (Exception e) {
            throw new IllegalStateException("会议纪要生成失败：" + e.getMessage(), e);
        }
    }
}
