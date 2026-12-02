package community.chat.config;

import org.junit.jupiter.api.Test;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.TaskExecutorRegistration;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.web.socket.config.annotation.SockJsServiceRegistration;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.StompWebSocketEndpointRegistration;
import org.springframework.web.socket.config.annotation.WebSocketTransportRegistration;

import java.lang.reflect.Field;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class WebSocketConfigTest {
    private final StompJwtAuthenticationInterceptor stompJwtAuthenticationInterceptor = mock(StompJwtAuthenticationInterceptor.class);
    private final SafeStompErrorHandler safeStompErrorHandler = new SafeStompErrorHandler();
    private final WebSocketConfig config = new WebSocketConfig(stompJwtAuthenticationInterceptor, safeStompErrorHandler);

    @Test
    void configuresInboundChannelExecutorAndAuthInterceptorForRealtimeTraffic() {
        ChannelRegistration registration = new ChannelRegistration();

        config.configureClientInboundChannel(registration);

        TaskExecutorRegistration executor = executorRegistration(registration);
        assertThat(integerField(executor, "corePoolSize")).isEqualTo(WebSocketConfig.INBOUND_CHANNEL_CORE_POOL_SIZE);
        assertThat(integerField(executor, "maxPoolSize")).isEqualTo(WebSocketConfig.INBOUND_CHANNEL_MAX_POOL_SIZE);
        assertThat(integerField(executor, "queueCapacity")).isEqualTo(WebSocketConfig.INBOUND_CHANNEL_QUEUE_CAPACITY);
        assertThat(interceptors(registration)).containsExactly(stompJwtAuthenticationInterceptor);
    }

    @Test
    void configuresOutboundChannelExecutorForFanOutTraffic() {
        ChannelRegistration registration = new ChannelRegistration();

        config.configureClientOutboundChannel(registration);

        TaskExecutorRegistration executor = executorRegistration(registration);
        assertThat(integerField(executor, "corePoolSize")).isEqualTo(WebSocketConfig.OUTBOUND_CHANNEL_CORE_POOL_SIZE);
        assertThat(integerField(executor, "maxPoolSize")).isEqualTo(WebSocketConfig.OUTBOUND_CHANNEL_MAX_POOL_SIZE);
        assertThat(integerField(executor, "queueCapacity")).isEqualTo(WebSocketConfig.OUTBOUND_CHANNEL_QUEUE_CAPACITY);
        assertThat(interceptors(registration)).isEmpty();
    }

    @Test
    void configuresWebSocketTransportLimitsForSlowOrOversizedClients() {
        WebSocketTransportRegistration registration = new WebSocketTransportRegistration();

        config.configureWebSocketTransport(registration);

        assertThat(integerField(registration, "messageSizeLimit"))
                .isEqualTo(WebSocketConfig.WEBSOCKET_MESSAGE_SIZE_LIMIT_BYTES);
        assertThat(integerField(registration, "sendBufferSizeLimit"))
                .isEqualTo(WebSocketConfig.WEBSOCKET_SEND_BUFFER_SIZE_LIMIT_BYTES);
        assertThat(integerField(registration, "sendTimeLimit"))
                .isEqualTo(WebSocketConfig.WEBSOCKET_SEND_TIME_LIMIT_MILLIS);
        assertThat(integerField(registration, "timeToFirstMessage"))
                .isEqualTo(WebSocketConfig.WEBSOCKET_TIME_TO_FIRST_MESSAGE_MILLIS);
    }

    @Test
    void registersNativeDrillEndpointWithoutRemovingSockJsClientEndpoint() {
        StompEndpointRegistry registry = mock(StompEndpointRegistry.class);
        StompWebSocketEndpointRegistration nativeEndpoint = mock(StompWebSocketEndpointRegistration.class);
        StompWebSocketEndpointRegistration sockJsEndpoint = mock(StompWebSocketEndpointRegistration.class);
        SockJsServiceRegistration sockJsService = mock(SockJsServiceRegistration.class);
        when(registry.addEndpoint(WebSocketConfig.NATIVE_CHAT_ENDPOINT)).thenReturn(nativeEndpoint);
        when(registry.addEndpoint(WebSocketConfig.SOCKJS_CHAT_ENDPOINT)).thenReturn(sockJsEndpoint);
        when(nativeEndpoint.setAllowedOriginPatterns(any())).thenReturn(nativeEndpoint);
        when(sockJsEndpoint.setAllowedOriginPatterns(any())).thenReturn(sockJsEndpoint);
        when(sockJsEndpoint.withSockJS()).thenReturn(sockJsService);

        config.registerStompEndpoints(registry);

        verify(registry).setErrorHandler(safeStompErrorHandler);
        verify(registry).addEndpoint(WebSocketConfig.NATIVE_CHAT_ENDPOINT);
        verify(registry).addEndpoint(WebSocketConfig.SOCKJS_CHAT_ENDPOINT);
        verify(nativeEndpoint).setAllowedOriginPatterns(any());
        verify(sockJsEndpoint).setAllowedOriginPatterns(any());
        verify(sockJsEndpoint).withSockJS();
    }

    private TaskExecutorRegistration executorRegistration(ChannelRegistration registration) {
        return (TaskExecutorRegistration) field(registration, "registration");
    }

    @SuppressWarnings("unchecked")
    private List<ChannelInterceptor> interceptors(ChannelRegistration registration) {
        return (List<ChannelInterceptor>) field(registration, "interceptors");
    }

    private Integer integerField(Object target, String name) {
        return (Integer) field(target, name);
    }

    private Object field(Object target, String name) {
        try {
            Field field = target.getClass().getDeclaredField(name);
            field.setAccessible(true);
            return field.get(target);
        } catch (ReflectiveOperationException ex) {
            throw new AssertionError("Could not read field " + name, ex);
        }
    }
}
