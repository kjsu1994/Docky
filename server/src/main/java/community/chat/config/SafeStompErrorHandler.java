package community.chat.config;

import org.springframework.messaging.Message;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.messaging.StompSubProtocolErrorHandler;

import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class SafeStompErrorHandler extends StompSubProtocolErrorHandler {
    static final String DEFAULT_STOMP_ERROR_MESSAGE = "실시간 연결 오류가 발생했습니다. 잠시 후 다시 시도해주세요.";

    private static final Pattern KOREAN_TEXT_PATTERN = Pattern.compile("[가-힣]");
    private static final Pattern KOREAN_SENTENCE_PATTERN = Pattern.compile("[가-힣][^.!?\\r\\n]*(?:[.!?]|$)");
    private static final Pattern TECHNICAL_MESSAGE_PATTERN = Pattern.compile(
            "\\b(accessdeniedexception|bearer|exception|failed|forbidden|http|illegalargument|io\\.jsonwebtoken|java\\.|jwt|nullpointer|org\\.|root_cause|sockjs|stack|stomp|trace|unauthorized|websocket)\\b",
            Pattern.CASE_INSENSITIVE
    );

    @Override
    public Message<byte[]> handleClientMessageProcessingError(Message<byte[]> clientMessage, Throwable ex) {
        return buildErrorMessage(resolveSafeMessage(ex), clientMessage);
    }

    @Override
    public Message<byte[]> handleErrorMessageToClient(Message<byte[]> errorMessage) {
        StompHeaderAccessor accessor = StompHeaderAccessor.wrap(errorMessage);
        String safeMessage = firstSafeMessage(
                accessor.getMessage(),
                new String(errorMessage.getPayload(), StandardCharsets.UTF_8)
        );
        return buildErrorMessage(safeMessage, errorMessage);
    }

    private String resolveSafeMessage(Throwable throwable) {
        Throwable current = throwable;
        int depth = 0;
        while (current != null && depth < 10) {
            String safeMessage = toSafeMessage(current.getMessage());
            if (safeMessage != null) {
                return safeMessage;
            }
            current = current.getCause();
            depth++;
        }
        return DEFAULT_STOMP_ERROR_MESSAGE;
    }

    private String firstSafeMessage(String... candidates) {
        for (String candidate : candidates) {
            String safeMessage = toSafeMessage(candidate);
            if (safeMessage != null) {
                return safeMessage;
            }
        }
        return DEFAULT_STOMP_ERROR_MESSAGE;
    }

    private String toSafeMessage(String message) {
        String normalized = normalize(message);
        if (normalized == null) {
            return null;
        }
        if (isSafeUserMessage(normalized)) {
            return normalized;
        }

        Matcher matcher = KOREAN_SENTENCE_PATTERN.matcher(normalized);
        while (matcher.find()) {
            String sentence = normalize(matcher.group());
            if (isSafeUserMessage(sentence)) {
                return sentence;
            }
        }
        return null;
    }

    private boolean isSafeUserMessage(String message) {
        return message != null
                && message.length() <= 120
                && KOREAN_TEXT_PATTERN.matcher(message).find()
                && !TECHNICAL_MESSAGE_PATTERN.matcher(message).find();
    }

    private String normalize(String message) {
        if (message == null) {
            return null;
        }
        String normalized = message.replaceAll("\\s+", " ").trim();
        return normalized.isEmpty() ? null : normalized;
    }

    private Message<byte[]> buildErrorMessage(String message, Message<?> sourceMessage) {
        String safeMessage = message == null ? DEFAULT_STOMP_ERROR_MESSAGE : message;
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.ERROR);
        accessor.setMessage(safeMessage);
        accessor.setLeaveMutable(true);

        StompHeaderAccessor sourceAccessor = sourceMessage == null
                ? null
                : MessageHeaderAccessor.getAccessor(sourceMessage, StompHeaderAccessor.class);
        if (sourceAccessor != null && sourceAccessor.getReceipt() != null) {
            accessor.setReceiptId(sourceAccessor.getReceipt());
        }

        return MessageBuilder.createMessage(
                safeMessage.getBytes(StandardCharsets.UTF_8),
                accessor.getMessageHeaders()
        );
    }
}
