package community.realtime;

import com.fasterxml.jackson.databind.ObjectMapper;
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
        verifyNoInteractions(messagingTemplate);
    }

    @Test
    void fallsBackToLocalWebSocketSendWhenRedisPublishFails() {
        RedisTemplate<String, Object> redisTemplate = mock(RedisTemplate.class);
        SimpMessageSendingOperations messagingTemplate = mock(SimpMessageSendingOperations.class);
        Map<String, Object> payload = Map.of("eventType", "game_action", "roomId", 10);
        doThrow(new IllegalStateException("redis unavailable"))
                .when(redisTemplate)
                .convertAndSend(eq(RealtimeFanoutPublisher.CHANNEL), org.mockito.ArgumentMatchers.any());
        RealtimeFanoutPublisher publisher = new RealtimeFanoutPublisher(redisTemplate, new ObjectMapper(), messagingTemplate);

        publisher.convertAndSend("/sub/game/catan/room/10", payload);

        verify(messagingTemplate).convertAndSend("/sub/game/catan/room/10", payload);
    }

    @Test
    void rejectsNonBrokerDestinations() {
        RedisTemplate<String, Object> redisTemplate = mock(RedisTemplate.class);
        SimpMessageSendingOperations messagingTemplate = mock(SimpMessageSendingOperations.class);
        RealtimeFanoutPublisher publisher = new RealtimeFanoutPublisher(redisTemplate, new ObjectMapper(), messagingTemplate);

        assertThatThrownBy(() -> publisher.convertAndSend("/queue/admin", Map.of()))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
