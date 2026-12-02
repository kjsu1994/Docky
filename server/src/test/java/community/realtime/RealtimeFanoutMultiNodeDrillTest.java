package community.realtime;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.connection.DefaultMessage;
import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.serializer.GenericJackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializer;
import org.springframework.messaging.simp.SimpMessageSendingOperations;

import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SuppressWarnings({"rawtypes", "unchecked"})
class RealtimeFanoutMultiNodeDrillTest {

    @Test
    void onePublishedEnvelopeIsForwardedByEachSubscribedBackendNode() {
        ObjectMapper objectMapper = new ObjectMapper();
        RedisTemplate<String, Object> publisherRedisTemplate = mock(RedisTemplate.class);
        RedisTemplate<String, Object> subscriberRedisTemplate = mock(RedisTemplate.class);
        SimpMessageSendingOperations publisherMessagingTemplate = mock(SimpMessageSendingOperations.class);
        SimpMessageSendingOperations nodeAMessagingTemplate = mock(SimpMessageSendingOperations.class);
        SimpMessageSendingOperations nodeBMessagingTemplate = mock(SimpMessageSendingOperations.class);
        RealtimeOperationsService operationsService = mock(RealtimeOperationsService.class);
        RedisSerializer serializer = new GenericJackson2JsonRedisSerializer();
        when(subscriberRedisTemplate.getValueSerializer()).thenReturn(serializer);

        RealtimeFanoutPublisher publisher = new RealtimeFanoutPublisher(
                publisherRedisTemplate,
                objectMapper,
                publisherMessagingTemplate,
                null,
                null,
                operationsService
        );
        RealtimeFanoutSubscriber nodeA = new RealtimeFanoutSubscriber(
                subscriberRedisTemplate,
                objectMapper,
                nodeAMessagingTemplate,
                null,
                operationsService
        );
        RealtimeFanoutSubscriber nodeB = new RealtimeFanoutSubscriber(
                subscriberRedisTemplate,
                objectMapper,
                nodeBMessagingTemplate,
                null,
                operationsService
        );

        publisher.convertAndSend("/sub/game/catan/room/10", Map.of("eventType", "game_action", "roomId", 10));

        ArgumentCaptor<RealtimeFanoutMessage> envelopeCaptor = ArgumentCaptor.forClass(RealtimeFanoutMessage.class);
        verify(publisherRedisTemplate).convertAndSend(eq(RealtimeFanoutPublisher.CHANNEL), envelopeCaptor.capture());
        Message redisMessage = new DefaultMessage(
                RealtimeFanoutPublisher.CHANNEL.getBytes(StandardCharsets.UTF_8),
                serializer.serialize(envelopeCaptor.getValue())
        );
        nodeA.onMessage(redisMessage, null);
        nodeB.onMessage(redisMessage, null);

        assertDelivered(nodeAMessagingTemplate);
        assertDelivered(nodeBMessagingTemplate);
        verify(operationsService).recordPublishSuccess("/sub/game/catan/room/10");
        verify(operationsService, times(2)).recordReceiveSuccess("/sub/game/catan/room/10");
    }

    private void assertDelivered(SimpMessageSendingOperations messagingTemplate) {
        ArgumentCaptor<Object> payloadCaptor = ArgumentCaptor.forClass(Object.class);
        verify(messagingTemplate).convertAndSend(eq("/sub/game/catan/room/10"), payloadCaptor.capture());
        assertThat(payloadCaptor.getValue())
                .isInstanceOf(Map.class)
                .extracting(value -> ((Map<?, ?>) value).get("eventType"))
                .isEqualTo("game_action");
    }
}
