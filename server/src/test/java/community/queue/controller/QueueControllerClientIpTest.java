package community.queue.controller;

import community.common.web.ClientIpResolver;
import community.queue.dto.QueueResponseDto;
import community.queue.service.QueueService;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import java.security.Principal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class QueueControllerClientIpTest {

    @Test
    void anonymousQueueUserUsesResolvedClientIp() {
        QueueService queueService = mock(QueueService.class);
        ClientIpResolver clientIpResolver = mock(ClientIpResolver.class);
        QueueController controller = new QueueController(queueService, clientIpResolver);
        MockHttpServletRequest request = new MockHttpServletRequest();

        when(clientIpResolver.resolve(request)).thenReturn("203.0.113.20");
        when(queueService.joinQueue("ANON:203.0.113.20"))
                .thenReturn(QueueResponseDto.builder().userId("ANON:203.0.113.20").build());

        QueueResponseDto response = controller.joinQueue(null, request).getBody();

        assertThat(response.getUserId()).isEqualTo("ANON:203.0.113.20");
        verify(queueService).joinQueue("ANON:203.0.113.20");
    }

    @Test
    void legacyQueueUserHeaderIsTrimmedAndBounded() {
        QueueService queueService = mock(QueueService.class);
        QueueController controller = new QueueController(queueService, mock(ClientIpResolver.class));
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("X-Queue-User", "  " + "x".repeat(120) + "\nignored  ");
        String expected = "ANON:" + "x".repeat(80);

        when(queueService.getQueueStatus(expected))
                .thenReturn(QueueResponseDto.builder().userId(expected).build());

        QueueResponseDto response = controller.getQueueStatus(null, request).getBody();

        assertThat(response.getUserId()).isEqualTo(expected);
        verify(queueService).getQueueStatus(expected);
    }

    @Test
    void authenticatedPrincipalTakesPrecedenceOverAnonymousQueueHeader() {
        QueueService queueService = mock(QueueService.class);
        QueueController controller = new QueueController(queueService, mock(ClientIpResolver.class));
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("X-Queue-User", "web-browser-id");
        Principal principal = () -> "member-7";

        when(queueService.joinQueue("member-7"))
                .thenReturn(QueueResponseDto.builder().userId("member-7").build());

        QueueResponseDto response = controller.joinQueue(principal, request).getBody();

        assertThat(response.getUserId()).isEqualTo("member-7");
        verify(queueService).joinQueue("member-7");
    }
}
