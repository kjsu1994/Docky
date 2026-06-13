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
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RealtimeFanoutSubscriberTest {

    @Test
    @SuppressWarnings({"rawtypes", "unchecked"})
    void forwardsRedisFanoutMessageToWebSocketDestination() {
        RedisTemplate<String, Object> redisTemplate = mock(RedisTemplate.class);
        SimpMessageSendingOperations messagingTemplate = mock(SimpMessageSendingOperations.class);
        RedisSerializer serializer = new GenericJackson2JsonRedisSerializer();
        RealtimeFanoutMessage fanoutMessage = new RealtimeFanoutMessage(
                "/sub/game/catan/room/10",
                "{\"eventType\":\"game_action\",\"roomId\":10}"
        );
        Message redisMessage = new DefaultMessage(
                RealtimeFanoutPublisher.CHANNEL.getBytes(StandardCharsets.UTF_8),
                serializer.serialize(fanoutMessage)
        );
        when(redisTemplate.getValueSerializer()).thenReturn(serializer);

        RealtimeFanoutSubscriber subscriber = new RealtimeFanoutSubscriber(
                redisTemplate,
                new ObjectMapper(),
                messagingTemplate
        );

        subscriber.onMessage(redisMessage, null);

        ArgumentCaptor<Object> payloadCaptor = ArgumentCaptor.forClass(Object.class);
        verify(messagingTemplate).convertAndSend(eq("/sub/game/catan/room/10"), payloadCaptor.capture());
        assertThat(payloadCaptor.getValue())
                .isInstanceOf(Map.class)
                .extracting(value -> ((Map<?, ?>) value).get("eventType"))
                .isEqualTo("game_action");
    }
}
