package community.realtime;

import com.fasterxml.jackson.databind.ObjectMapper;
import community.admin.notification.service.OperationalAlertService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.messaging.simp.SimpMessageSendingOperations;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

@SuppressWarnings("unchecked")
class RealtimeFanoutPublisherTest {

    @Test
    void publishesDestinationAndJsonPayloadToSharedFanoutChannel() {
        RedisTemplate<String, Object> redisTemplate = mock(RedisTemplate.class);
        SimpMessageSendingOperations messagingTemplate = mock(SimpMessageSendingOperations.class);
        RealtimeFanoutPublisher publisher = new RealtimeFanoutPublisher(redisTemplate, new ObjectMapper(), messagingTemplate);

        publisher.convertAndSend("/sub/game/catan/room/10", Map.of("eventType", "game_action", "roomId", 10));

        ArgumentCaptor<RealtimeFanoutMessage> messageCaptor = ArgumentCaptor.forClass(RealtimeFanoutMessage.class);
        verify(redisTemplate).convertAndSend(eq(RealtimeFanoutPublisher.CHANNEL), messageCaptor.capture());
        assertThat(messageCaptor.getValue().getDestination()).isEqualTo("/sub/game/catan/room/10");
        assertThat(messageCaptor.getValue().getPayloadJson()).contains("\"eventType\":\"game_action\"");
        assertThat(messageCaptor.getValue().getMessageId()).isNotBlank();
        assertThat(messageCaptor.getValue().getPublishedAt()).isNotBlank();
        assertThat(messageCaptor.getValue().getPublisherId()).isNotBlank();
        verifyNoInteractions(messagingTemplate);
    }

    @Test
    void fallsBackToLocalWebSocketSendWhenRedisPublishFails() {
        RedisTemplate<String, Object> redisTemplate = mock(RedisTemplate.class);
        SimpMessageSendingOperations messagingTemplate = mock(SimpMessageSendingOperations.class);
        OperationalAlertService operationalAlertService = mock(OperationalAlertService.class);
        RealtimeOperationsService realtimeOperationsService = mock(RealtimeOperationsService.class);
        Map<String, Object> payload = Map.of("eventType", "game_action", "roomId", 10);
        doThrow(new IllegalStateException("redis unavailable"))
                .when(redisTemplate)
                .convertAndSend(eq(RealtimeFanoutPublisher.CHANNEL), org.mockito.ArgumentMatchers.any());
        RealtimeFanoutPublisher publisher = new RealtimeFanoutPublisher(
                redisTemplate,
                new ObjectMapper(),
                messagingTemplate,
                operationalAlertService,
                null,
                realtimeOperationsService
        );

        publisher.convertAndSend("/sub/game/catan/room/10", payload);

        verify(messagingTemplate).convertAndSend("/sub/game/catan/room/10", payload);
        verify(operationalAlertService).notifyRealtimeFanoutFailure(
                eq("publish"),
                eq("/sub/game/catan/room/10"),
                org.mockito.ArgumentMatchers.any(IllegalStateException.class)
        );
        verify(realtimeOperationsService).recordPublishFailure(
                eq("/sub/game/catan/room/10"),
                org.mockito.ArgumentMatchers.any(IllegalStateException.class)
        );
    }

    @Test
    void recordsReplayEnvelopeBeforePublishingFanoutMessage() {
        RedisTemplate<String, Object> redisTemplate = mock(RedisTemplate.class);
        SimpMessageSendingOperations messagingTemplate = mock(SimpMessageSendingOperations.class);
        RealtimeReplayService realtimeReplayService = mock(RealtimeReplayService.class);
        RealtimeFanoutPublisher publisher = new RealtimeFanoutPublisher(
                redisTemplate,
                new ObjectMapper(),
                messagingTemplate,
                null,
                realtimeReplayService
        );

        publisher.convertAndSend("/sub/game/catan/room/10", Map.of("eventType", "game_action", "roomId", 10));

        ArgumentCaptor<RealtimeFanoutMessage> replayCaptor = ArgumentCaptor.forClass(RealtimeFanoutMessage.class);
        ArgumentCaptor<RealtimeFanoutMessage> publishCaptor = ArgumentCaptor.forClass(RealtimeFanoutMessage.class);
        verify(realtimeReplayService).record(replayCaptor.capture());
        verify(redisTemplate).convertAndSend(eq(RealtimeFanoutPublisher.CHANNEL), publishCaptor.capture());
        assertThat(publishCaptor.getValue()).isSameAs(replayCaptor.getValue());
        assertThat(replayCaptor.getValue().getMessageId()).isNotBlank();
    }

    @Test
    void usesPayloadEventIdAsReplayMessageIdWhenPresent() {
        RedisTemplate<String, Object> redisTemplate = mock(RedisTemplate.class);
        SimpMessageSendingOperations messagingTemplate = mock(SimpMessageSendingOperations.class);
        RealtimeFanoutPublisher publisher = new RealtimeFanoutPublisher(redisTemplate, new ObjectMapper(), messagingTemplate);

        publisher.convertAndSend("/sub/game/catan/room/10", Map.of("eventId", "event-1", "eventType", "game_action"));

        ArgumentCaptor<RealtimeFanoutMessage> messageCaptor = ArgumentCaptor.forClass(RealtimeFanoutMessage.class);
        verify(redisTemplate).convertAndSend(eq(RealtimeFanoutPublisher.CHANNEL), messageCaptor.capture());
        assertThat(messageCaptor.getValue().getMessageId()).isEqualTo("event-1");
    }

    @Test
    void recordsPublishOperationalMetrics() {
        RedisTemplate<String, Object> redisTemplate = mock(RedisTemplate.class);
        SimpMessageSendingOperations messagingTemplate = mock(SimpMessageSendingOperations.class);
        RealtimeOperationsService realtimeOperationsService = mock(RealtimeOperationsService.class);
        RealtimeFanoutPublisher publisher = new RealtimeFanoutPublisher(
                redisTemplate,
                new ObjectMapper(),
                messagingTemplate,
                null,
                null,
                realtimeOperationsService
        );

        publisher.convertAndSend("/sub/chat/room/3", Map.of("messageId", 101L));

        verify(realtimeOperationsService).recordPublishSuccess("/sub/chat/room/3");
    }

    @Test
    void rejectsNonBrokerDestinations() {
        RedisTemplate<String, Object> redisTemplate = mock(RedisTemplate.class);
        SimpMessageSendingOperations messagingTemplate = mock(SimpMessageSendingOperations.class);
        RealtimeFanoutPublisher publisher = new RealtimeFanoutPublisher(redisTemplate, new ObjectMapper(), messagingTemplate);

        assertThatThrownBy(() -> publisher.convertAndSend("/queue/admin", Map.of()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsUnsupportedSubDestinationsBeforeRedisPublish() {
        RedisTemplate<String, Object> redisTemplate = mock(RedisTemplate.class);
        SimpMessageSendingOperations messagingTemplate = mock(SimpMessageSendingOperations.class);
        RealtimeFanoutPublisher publisher = new RealtimeFanoutPublisher(redisTemplate, new ObjectMapper(), messagingTemplate);

        assertThatThrownBy(() -> publisher.convertAndSend("/sub/admin/notifications", Map.of()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> publisher.convertAndSend("/sub/game/not-a-game/room/10", Map.of()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> publisher.convertAndSend("/sub/game/arena/room/14", Map.of()))
                .isInstanceOf(IllegalArgumentException.class);

        verifyNoInteractions(redisTemplate, messagingTemplate);
    }

    @Test
    void allowsRegisteredVideoGameChatAndSignalDestinations() {
        RedisTemplate<String, Object> redisTemplate = mock(RedisTemplate.class);
        SimpMessageSendingOperations messagingTemplate = mock(SimpMessageSendingOperations.class);
        RealtimeFanoutPublisher publisher = new RealtimeFanoutPublisher(redisTemplate, new ObjectMapper(), messagingTemplate);

        publisher.convertAndSend("/sub/game/arena/room/14/chat", Map.of("messageId", "m1"));
        publisher.convertAndSend("/sub/game/video/arena/room/14/signal", Map.of("eventId", "s1"));

        ArgumentCaptor<RealtimeFanoutMessage> messageCaptor = ArgumentCaptor.forClass(RealtimeFanoutMessage.class);
        verify(redisTemplate, org.mockito.Mockito.times(2))
                .convertAndSend(eq(RealtimeFanoutPublisher.CHANNEL), messageCaptor.capture());
        assertThat(messageCaptor.getAllValues())
                .extracting(RealtimeFanoutMessage::getDestination)
                .containsExactly(
                        "/sub/game/arena/room/14/chat",
                        "/sub/game/video/arena/room/14/signal"
                );
        verifyNoInteractions(messagingTemplate);
    }
}
