package community.realtime;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.exception.ExceptionController;
import community.member.entity.Member;
import community.member.service.MemberService;
import org.junit.jupiter.api.Test;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class RealtimeReplayControllerTest {

    @Test
    void replayVideoGameRoomUsesVideoDestinationAndMembershipCheck() throws Exception {
        Fixture fixture = fixture();
        when(fixture.destinationAccessService.requireVideoGameRoomAccess("arena", 14L, 77L)).thenReturn("arena");
        when(fixture.realtimeReplayService.recent("/sub/game/video/arena/room/14", 25, "m1"))
                .thenReturn(response("/sub/game/video/arena/room/14"));

        fixture.mockMvc.perform(get("/realtime/replay/game/video/arena/rooms/14")
                        .param("limit", "25")
                        .param("after_message_id", "m1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.destination").value("/sub/game/video/arena/room/14"))
                .andExpect(jsonPath("$.events[0].message_id").value("m2"));

        verify(fixture.destinationAccessService).requireVideoGameRoomAccess("arena", 14L, 77L);
        verify(fixture.realtimeReplayService).recent("/sub/game/video/arena/room/14", 25, "m1");
    }

    @Test
    void replayChatRoomResponseKeepsSnakeCaseReconnectContract() throws Exception {
        Fixture fixture = fixture();
        when(fixture.realtimeReplayService.recent("/sub/chat/room/3", 25, "m1"))
                .thenReturn(response("/sub/chat/room/3", 25, "m1"));

        fixture.mockMvc.perform(get("/realtime/replay/chat/rooms/3")
                        .param("limit", "25")
                        .param("after_message_id", "m1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.destination").value("/sub/chat/room/3"))
                .andExpect(jsonPath("$.limit").value(25))
                .andExpect(jsonPath("$.after_message_id").value("m1"))
                .andExpect(jsonPath("$.after_message_id_found").value(true))
                .andExpect(jsonPath("$.full_sync_required").value(false))
                .andExpect(jsonPath("$.replayed_at").value("2026-06-14T00:00:00+09:00"))
                .andExpect(jsonPath("$.returned_count").value(1))
                .andExpect(jsonPath("$.events[0].message_id").value("m2"))
                .andExpect(jsonPath("$.events[0].published_at").value("2026-06-14T00:00:00Z"))
                .andExpect(jsonPath("$.events[0].publisher_id").value("test-node"))
                .andExpect(jsonPath("$.afterMessageId").doesNotExist())
                .andExpect(jsonPath("$.afterMessageIdFound").doesNotExist())
                .andExpect(jsonPath("$.fullSyncRequired").doesNotExist())
                .andExpect(jsonPath("$.replayedAt").doesNotExist())
                .andExpect(jsonPath("$.returnedCount").doesNotExist())
                .andExpect(jsonPath("$.events[0].messageId").doesNotExist())
                .andExpect(jsonPath("$.events[0].publishedAt").doesNotExist())
                .andExpect(jsonPath("$.events[0].publisherId").doesNotExist());

        verify(fixture.destinationAccessService).requireChatRoomAccess(3L, 77L);
        verify(fixture.realtimeReplayService).recent("/sub/chat/room/3", 25, "m1");
    }

    @Test
    void replayBoardGameChatUsesNormalizedGameDestination() throws Exception {
        Fixture fixture = fixture();
        when(fixture.destinationAccessService.requireGameRoomAccess("catan", 13L, 77L)).thenReturn("catan");
        when(fixture.realtimeReplayService.recent("/sub/game/catan/room/13/chat", 50, null))
                .thenReturn(response("/sub/game/catan/room/13/chat"));

        fixture.mockMvc.perform(get("/realtime/replay/game/catan/rooms/13/chat"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.destination").value("/sub/game/catan/room/13/chat"));

        verify(fixture.destinationAccessService).requireGameRoomAccess("catan", 13L, 77L);
        verify(fixture.realtimeReplayService).recent(eq("/sub/game/catan/room/13/chat"), eq(50), eq(null));
    }

    @Test
    void replayGameRoomUsesStateDestinationAccess() throws Exception {
        Fixture fixture = fixture();
        when(fixture.destinationAccessService.requireGameRoomStateAccess("catan", 13L, 77L)).thenReturn("catan");
        when(fixture.realtimeReplayService.recent("/sub/game/catan/room/13", 50, null))
                .thenReturn(response("/sub/game/catan/room/13"));

        fixture.mockMvc.perform(get("/realtime/replay/game/catan/rooms/13"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.destination").value("/sub/game/catan/room/13"));

        verify(fixture.destinationAccessService).requireGameRoomStateAccess("catan", 13L, 77L);
        verify(fixture.realtimeReplayService).recent(eq("/sub/game/catan/room/13"), eq(50), eq(null));
    }

    @Test
    void replayGameRoomRejectsNonMemberBeforeReadingReplay() throws Exception {
        Fixture fixture = fixture();
        when(fixture.destinationAccessService.requireGameRoomStateAccess("catan", 13L, 77L))
                .thenThrow(new BusinessLogicException(ExceptionCode.ACCESS_DENIED));

        fixture.mockMvc.perform(get("/realtime/replay/game/catan/rooms/13"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));

        verify(fixture.destinationAccessService).requireGameRoomStateAccess("catan", 13L, 77L);
        verifyNoInteractions(fixture.realtimeReplayService);
    }

    @Test
    void replayGameRoomRejectsVideoGameCodeBeforeUnsupportedReplayRead() throws Exception {
        Fixture fixture = fixture();
        when(fixture.destinationAccessService.requireGameRoomStateAccess("arena", 14L, 77L))
                .thenThrow(new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE));

        fixture.mockMvc.perform(get("/realtime/replay/game/arena/rooms/14"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT_VALUE"));

        verify(fixture.destinationAccessService).requireGameRoomStateAccess("arena", 14L, 77L);
        verifyNoInteractions(fixture.realtimeReplayService);
    }

    private Fixture fixture() {
        RealtimeReplayService realtimeReplayService = mock(RealtimeReplayService.class);
        RealtimeDestinationAccessService destinationAccessService = mock(RealtimeDestinationAccessService.class);
        MemberService memberService = mock(MemberService.class);
        Member member = new Member();
        member.setMemberId(77L);
        when(memberService.loginMemberFindByToken()).thenReturn(member);
        RealtimeReplayController controller = new RealtimeReplayController(
                realtimeReplayService,
                destinationAccessService,
                memberService
        );
        return new Fixture(
                MockMvcBuilders.standaloneSetup(controller)
                        .setControllerAdvice(new ExceptionController())
                        .setMessageConverters(snakeCaseJsonConverter())
                        .build(),
                realtimeReplayService,
                destinationAccessService
        );
    }

    private RealtimeReplayDto.Response response(String destination) {
        return response(destination, 50, null);
    }

    private RealtimeReplayDto.Response response(String destination, Integer limit, String afterMessageId) {
        return RealtimeReplayDto.Response.builder()
                .destination(destination)
                .limit(limit)
                .afterMessageId(afterMessageId)
                .afterMessageIdFound(afterMessageId == null ? null : true)
                .fullSyncRequired(false)
                .replayedAt("2026-06-14T00:00:00+09:00")
                .returnedCount(1)
                .events(List.of(RealtimeReplayDto.Event.builder()
                        .messageId("m2")
                        .publishedAt("2026-06-14T00:00:00Z")
                        .publisherId("test-node")
                        .payload(Map.of("eventType", "ACTION"))
                        .build()))
                .build();
    }

    private MappingJackson2HttpMessageConverter snakeCaseJsonConverter() {
        ObjectMapper objectMapper = new ObjectMapper()
                .setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE);
        return new MappingJackson2HttpMessageConverter(objectMapper);
    }

    private static class Fixture {
        private final MockMvc mockMvc;
        private final RealtimeReplayService realtimeReplayService;
        private final RealtimeDestinationAccessService destinationAccessService;

        private Fixture(MockMvc mockMvc,
                        RealtimeReplayService realtimeReplayService,
                        RealtimeDestinationAccessService destinationAccessService) {
            this.mockMvc = mockMvc;
            this.realtimeReplayService = realtimeReplayService;
            this.destinationAccessService = destinationAccessService;
        }
    }
}
