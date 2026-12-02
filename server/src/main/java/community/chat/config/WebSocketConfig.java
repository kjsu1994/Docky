package community.chat.config;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketTransportRegistration;

@Configuration
@EnableWebSocketMessageBroker
@RequiredArgsConstructor
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {
    static final int INBOUND_CHANNEL_CORE_POOL_SIZE = 8;
    static final int INBOUND_CHANNEL_MAX_POOL_SIZE = 32;
    static final int INBOUND_CHANNEL_QUEUE_CAPACITY = 500;
    static final int OUTBOUND_CHANNEL_CORE_POOL_SIZE = 8;
    static final int OUTBOUND_CHANNEL_MAX_POOL_SIZE = 32;
    static final int OUTBOUND_CHANNEL_QUEUE_CAPACITY = 1000;
    static final int WEBSOCKET_MESSAGE_SIZE_LIMIT_BYTES = 512 * 1024;
    static final int WEBSOCKET_SEND_BUFFER_SIZE_LIMIT_BYTES = 1024 * 1024;
    static final int WEBSOCKET_SEND_TIME_LIMIT_MILLIS = 15_000;
    static final int WEBSOCKET_TIME_TO_FIRST_MESSAGE_MILLIS = 10_000;
    static final String SOCKJS_CHAT_ENDPOINT = "/ws/chat";
    static final String NATIVE_CHAT_ENDPOINT = "/ws/chat-native";

    private final StompJwtAuthenticationInterceptor stompJwtAuthenticationInterceptor;
    private final SafeStompErrorHandler safeStompErrorHandler;

    @Value("${app.cors.allowed-origin-patterns:https://docky.co.kr,https://www.docky.co.kr,http://localhost,http://localhost:*,http://127.0.0.1,http://127.0.0.1:*}")
    private String[] allowedOriginPatterns;

    @Override
    public void configureMessageBroker(MessageBrokerRegistry config) {
        config.enableSimpleBroker("/sub");
        config.setApplicationDestinationPrefixes("/pub");
    }

    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        registration.taskExecutor()
                .corePoolSize(INBOUND_CHANNEL_CORE_POOL_SIZE)
                .maxPoolSize(INBOUND_CHANNEL_MAX_POOL_SIZE)
                .queueCapacity(INBOUND_CHANNEL_QUEUE_CAPACITY);
        registration.interceptors(stompJwtAuthenticationInterceptor);
    }

    @Override
    public void configureClientOutboundChannel(ChannelRegistration registration) {
        registration.taskExecutor()
                .corePoolSize(OUTBOUND_CHANNEL_CORE_POOL_SIZE)
                .maxPoolSize(OUTBOUND_CHANNEL_MAX_POOL_SIZE)
                .queueCapacity(OUTBOUND_CHANNEL_QUEUE_CAPACITY);
    }

    @Override
    public void configureWebSocketTransport(WebSocketTransportRegistration registry) {
        registry.setMessageSizeLimit(WEBSOCKET_MESSAGE_SIZE_LIMIT_BYTES)
                .setSendBufferSizeLimit(WEBSOCKET_SEND_BUFFER_SIZE_LIMIT_BYTES)
                .setSendTimeLimit(WEBSOCKET_SEND_TIME_LIMIT_MILLIS)
                .setTimeToFirstMessage(WEBSOCKET_TIME_TO_FIRST_MESSAGE_MILLIS);
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        registry.setErrorHandler(safeStompErrorHandler);
        registry.addEndpoint(NATIVE_CHAT_ENDPOINT)
                .setAllowedOriginPatterns(allowedOriginPatterns);
        registry.addEndpoint(SOCKJS_CHAT_ENDPOINT)
                .setAllowedOriginPatterns(allowedOriginPatterns)
                .withSockJS();
    }
}
