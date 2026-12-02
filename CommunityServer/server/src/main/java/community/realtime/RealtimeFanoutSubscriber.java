package community.realtime;

import com.fasterxml.jackson.databind.ObjectMapper;
import community.admin.notification.service.OperationalAlertService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.messaging.simp.SimpMessageSendingOperations;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

@Slf4j
@Service
public class RealtimeFanoutSubscriber implements MessageListener {
    private final RedisTemplate<String, Object> redisTemplate;
    private final ObjectMapper objectMapper;
    private final SimpMessageSendingOperations messagingTemplate;
    private final OperationalAlertService operationalAlertService;
    private final RealtimeOperationsService realtimeOperationsService;

    public RealtimeFanoutSubscriber(RedisTemplate<String, Object> redisTemplate,
                                    ObjectMapper objectMapper,
                                    SimpMessageSendingOperations messagingTemplate) {
        this(redisTemplate, objectMapper, messagingTemplate, null, null);
    }

    public RealtimeFanoutSubscriber(RedisTemplate<String, Object> redisTemplate,
                                    ObjectMapper objectMapper,
                                    SimpMessageSendingOperations messagingTemplate,
                                    OperationalAlertService operationalAlertService) {
        this(redisTemplate, objectMapper, messagingTemplate, operationalAlertService, null);
    }

    @Autowired
    public RealtimeFanoutSubscriber(RedisTemplate<String, Object> redisTemplate,
                                    ObjectMapper objectMapper,
                                    SimpMessageSendingOperations messagingTemplate,
                                    OperationalAlertService operationalAlertService,
                                    RealtimeOperationsService realtimeOperationsService) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
        this.messagingTemplate = messagingTemplate;
        this.operationalAlertService = operationalAlertService;
        this.realtimeOperationsService = realtimeOperationsService;
    }

    @Override
    public void onMessage(Message message, byte[] pattern) {
        String destination = "unknown";
        try {
            RealtimeFanoutMessage fanoutMessage = (RealtimeFanoutMessage) redisTemplate
                    .getValueSerializer()
                    .deserialize(message.getBody());
            if (fanoutMessage == null
                    || !StringUtils.hasText(fanoutMessage.getDestination())
                    || !StringUtils.hasText(fanoutMessage.getPayloadJson())) {
                return;
            }
            destination = fanoutMessage.getDestination();
            if (!destination.startsWith("/sub/")) {
                IllegalArgumentException ex = new IllegalArgumentException("Realtime fanout destination must start with /sub/");
                if (realtimeOperationsService != null) {
                    realtimeOperationsService.recordReceiveRejected(destination, ex);
                }
                throw ex;
            }
            Object payload = objectMapper.readValue(fanoutMessage.getPayloadJson(), Object.class);
            messagingTemplate.convertAndSend(destination, payload);
            if (realtimeOperationsService != null) {
                realtimeOperationsService.recordReceiveSuccess(destination);
            }
        } catch (Exception ex) {
            log.error("Realtime fanout receive failed. errorType={}", ex.getClass().getSimpleName(), ex);
            if (realtimeOperationsService != null && shouldRecordReceiveFailure(destination, ex)) {
                realtimeOperationsService.recordReceiveFailure(destination, ex);
            }
            if (operationalAlertService != null) {
                operationalAlertService.notifyRealtimeFanoutFailure("receive", destination, ex);
            }
        }
    }

    private boolean shouldRecordReceiveFailure(String destination, Exception ex) {
        return !(ex instanceof IllegalArgumentException
                && StringUtils.hasText(destination)
                && !destination.startsWith("/sub/"));
    }
}
