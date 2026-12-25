package com.mind.mobile.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mind.mobile.entity.*;
import com.mind.mobile.mapper.*;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class MobileSummaryServiceTest {

    @Test
    void generatesSummaryFromMeetingProcessData() throws Exception {
        MobileSummaryMapper summaryMapper = mock(MobileSummaryMapper.class);
        MobileMeetingMapper meetingMapper = mock(MobileMeetingMapper.class);
        MobileChatMessageMapper chatMapper = mock(MobileChatMessageMapper.class);
        MobileAnnotationMapper annotationMapper = mock(MobileAnnotationMapper.class);
        MobileVoteMapper voteMapper = mock(MobileVoteMapper.class);
        MobileTaskMapper taskMapper = mock(MobileTaskMapper.class);

        MobileMeeting meeting = new MobileMeeting();
        meeting.setId(11L); meeting.setSubject("化学"); meeting.setTitle("原电池教研"); meeting.setAgenda("LESSON_REVIEW");
        when(meetingMapper.selectById(11L)).thenReturn(meeting);

        MobileAnnotation annotation = new MobileAnnotation();
        annotation.setType("TEXT"); annotation.setContent("这里需要强调电子流向");
        when(annotationMapper.selectList(any())).thenReturn(List.of(annotation));
        MobileChatMessage chat = new MobileChatMessage();
        chat.setContent("讨论如何通过实验帮助学生理解原电池");
        when(chatMapper.selectList(any())).thenReturn(List.of(chat));
        MobileVote vote = new MobileVote(); vote.setTitle("是否通过教案"); vote.setStatus(1);
        when(voteMapper.selectList(any())).thenReturn(List.of(vote));
        MobileTask task = new MobileTask(); task.setTitle("修改教案"); task.setAssigneeId(27L);
        when(taskMapper.selectList(any())).thenReturn(List.of(task));
        when(summaryMapper.selectOne(any())).thenReturn(null);

        MobileSummaryService service = new MobileSummaryService(
                summaryMapper, meetingMapper, chatMapper, annotationMapper, voteMapper, taskMapper);
        MobileSummary summary = service.generate(11L);

        assertEquals(11L, summary.getMeetingId());
        assertEquals(1, summary.getAutoGenerate());
        assertEquals(0, summary.getIsConfirmed());
        var content = new ObjectMapper().readTree(summary.getContent());
        assertEquals("批注：这里需要强调电子流向", content.path("discussion").get(0).asText());
        assertEquals("讨论：讨论如何通过实验帮助学生理解原电池", content.path("discussion").get(1).asText());
        assertTrue(content.path("decisions").get(0).asText().contains("是否通过教案"));
        assertTrue(content.path("tasks").get(0).asText().contains("修改教案"));
        verify(summaryMapper).insert(summary);
    }
}
