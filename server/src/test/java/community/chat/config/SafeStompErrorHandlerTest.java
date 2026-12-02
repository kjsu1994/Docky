package community.chat.config;

import org.junit.jupiter.api.Test;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.security.access.AccessDeniedException;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class SafeStompErrorHandlerTest {
    private final SafeStompErrorHandler handler = new SafeStompErrorHandler();

    @Test
    void preservesSafeKoreanAccessDeniedMessageFromWrappedClientError() {
        Message<byte[]> clientMessage = clientMessageWithReceipt("receipt-1");
        MessageDeliveryException exception = new MessageDeliveryException(
                clientMessage,
                "Failed to send message to ExecutorSubscribableChannel[clientInboundChannel]",
                new AccessDeniedException("이 방의 실시간 구독 권한이 없습니다.")
        );

        Message<byte[]> result = handler.handleClientMessageProcessingError(clientMessage, exception);

        StompHeaderAccessor accessor = StompHeaderAccessor.wrap(result);
        String payload = new String(result.getPayload(), StandardCharsets.UTF_8);
        assertThat(accessor.getCommand()).isEqualTo(StompCommand.ERROR);
        assertThat(accessor.getMessage()).isEqualTo("이 방의 실시간 구독 권한이 없습니다.");
        assertThat(accessor.getReceiptId()).isEqualTo("receipt-1");
        assertThat(payload).isEqualTo("이 방의 실시간 구독 권한이 없습니다.");
        assertThat(payload).doesNotContain("Failed", "AccessDeniedException", "ExecutorSubscribableChannel");
    }

    @Test
    void fallsBackForTechnicalClientErrorMessages() {
        Message<byte[]> result = handler.handleClientMessageProcessingError(
                clientMessageWithReceipt(null),
                new IllegalStateException("root_cause: java.lang.NullPointerException")
        );

        StompHeaderAccessor accessor = StompHeaderAccessor.wrap(result);
        String payload = new String(result.getPayload(), StandardCharsets.UTF_8);
        assertThat(accessor.getMessage()).isEqualTo(SafeStompErrorHandler.DEFAULT_STOMP_ERROR_MESSAGE);
        assertThat(payload).isEqualTo(SafeStompErrorHandler.DEFAULT_STOMP_ERROR_MESSAGE);
        assertThat(payload).doesNotContain("root_cause", "java.lang", "NullPointerException");
    }

    @Test
    void sanitizesBrokerErrorFramesBeforeSendingToClient() {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.ERROR);
        accessor.setMessage("Failed to send message to ExecutorSubscribableChannel[clientInboundChannel]");
        accessor.setLeaveMutable(true);
        Message<byte[]> brokerError = MessageBuilder.createMessage(
                "root_cause: org.springframework.messaging.MessageDeliveryException".getBytes(StandardCharsets.UTF_8),
                accessor.getMessageHeaders()
        );

        Message<byte[]> result = handler.handleErrorMessageToClient(brokerError);

        StompHeaderAccessor resultAccessor = StompHeaderAccessor.wrap(result);
        String payload = new String(result.getPayload(), StandardCharsets.UTF_8);
        assertThat(resultAccessor.getCommand()).isEqualTo(StompCommand.ERROR);
        assertThat(resultAccessor.getMessage()).isEqualTo(SafeStompErrorHandler.DEFAULT_STOMP_ERROR_MESSAGE);
        assertThat(payload).isEqualTo(SafeStompErrorHandler.DEFAULT_STOMP_ERROR_MESSAGE);
        assertThat(payload).doesNotContain("root_cause", "MessageDeliveryException", "ExecutorSubscribableChannel");
    }

    private Message<byte[]> clientMessageWithReceipt(String receipt) {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        accessor.setDestination("/sub/chat/room/10");
        if (receipt != null) {
            accessor.setReceipt(receipt);
        }
        accessor.setLeaveMutable(true);
        return MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
    }
}
