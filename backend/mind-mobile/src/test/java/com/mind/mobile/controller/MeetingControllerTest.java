package com.mind.mobile.controller;

import cn.dev33.satoken.stp.StpUtil;
import com.mind.mobile.entity.MobileMeeting;
import com.mind.mobile.mapper.MobileMeetingMapper;
import com.mind.mobile.mapper.MobileMeetingMemberMapper;
import com.mind.mobile.service.MobileSummaryService;
import com.mind.system.mapper.UserMapper;
import com.mind.system.service.TeacherClassService;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.*;

class MeetingControllerTest {

    @Test
    void closeMeetingAutomaticallyGeneratesSummary() {
        MobileMeetingMapper meetingMapper = mock(MobileMeetingMapper.class);
        MobileMeetingMemberMapper memberMapper = mock(MobileMeetingMemberMapper.class);
        UserMapper userMapper = mock(UserMapper.class);
        TeacherClassService teacherClassService = mock(TeacherClassService.class);
        MobileSummaryService summaryService = mock(MobileSummaryService.class);
        MobileMeeting meeting = new MobileMeeting();
        meeting.setId(11L); meeting.setHostId(1L); meeting.setStatus(1);
        when(meetingMapper.selectById(11L)).thenReturn(meeting);

        MeetingController controller = new MeetingController(
                meetingMapper, memberMapper, userMapper, teacherClassService, summaryService);
        try (MockedStatic<StpUtil> ignored = mockStatic(StpUtil.class)) {
            ignored.when(StpUtil::getLoginIdAsLong).thenReturn(1L);
            var result = controller.control(11L, Map.of("action", "close"));
            assertEquals(200, result.getCode());
        }

        assertEquals(2, meeting.getStatus());
        verify(meetingMapper).updateById(meeting);
        verify(memberMapper).update(isNull(), any());
        verify(summaryService).generate(11L);
    }

    @Test
    void repeatedCloseDoesNotOverwriteConfirmedSummary() {
        MobileMeetingMapper meetingMapper = mock(MobileMeetingMapper.class);
        MobileMeetingMemberMapper memberMapper = mock(MobileMeetingMemberMapper.class);
        MobileSummaryService summaryService = mock(MobileSummaryService.class);
        MobileMeeting meeting = new MobileMeeting();
        meeting.setId(11L); meeting.setHostId(1L); meeting.setStatus(2);
        when(meetingMapper.selectById(11L)).thenReturn(meeting);
        MeetingController controller = new MeetingController(
                meetingMapper, memberMapper, mock(UserMapper.class), mock(TeacherClassService.class), summaryService);

        try (MockedStatic<StpUtil> ignored = mockStatic(StpUtil.class)) {
            ignored.when(StpUtil::getLoginIdAsLong).thenReturn(1L);
            var result = controller.control(11L, Map.of("action", "close"));
            assertEquals(400, result.getCode());
        }
        verify(summaryService, never()).generate(any());
        verify(meetingMapper, never()).updateById(any(MobileMeeting.class));
    }
}
