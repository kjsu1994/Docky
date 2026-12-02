package community.queue.controller;

import community.common.web.ClientIpResolver;
import community.queue.dto.QueueResponseDto;
import community.queue.service.QueueAdmissionRateLimiter;
import community.queue.service.QueueService;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import java.security.Principal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class QueueControllerClientIpTest {

    @Test
    void anonymousQueueUserUsesResolvedClientIp() {
        QueueService queueService = mock(QueueService.class);
        ClientIpResolver clientIpResolver = mock(ClientIpResolver.class);
        QueueController controller = new QueueController(queueService, clientIpResolver, mock(QueueAdmissionRateLimiter.class));
        MockHttpServletRequest request = new MockHttpServletRequest();

        when(clientIpResolver.resolve(request)).thenReturn("203.0.113.20");
        when(queueService.joinQueue("ANON:203.0.113.20"))
                .thenReturn(QueueResponseDto.builder().userId("ANON:203.0.113.20").build());

        QueueResponseDto response = controller.joinQueue(null, request).getBody();

        assertThat(response.getUserId()).isEqualTo("ANON:203.0.113.20");
        verify(queueService).joinQueue("ANON:203.0.113.20");
    }

    @Test
    void validAnonymousQueueUserHeaderIsUsed() {
        QueueService queueService = mock(QueueService.class);
        ClientIpResolver clientIpResolver = mock(ClientIpResolver.class);
        QueueAdmissionRateLimiter queueAdmissionRateLimiter = mock(QueueAdmissionRateLimiter.class);
        QueueController controller = new QueueController(queueService, clientIpResolver, queueAdmissionRateLimiter);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("X-Queue-User", "  web-123e4567-e89b-12d3-a456-426614174000  ");
        String expected = "ANON:web-123e4567-e89b-12d3-a456-426614174000";

        when(clientIpResolver.resolve(request)).thenReturn("203.0.113.20");
        when(queueService.getQueueStatus(expected))
                .thenReturn(QueueResponseDto.builder().userId(expected).build());

        QueueResponseDto response = controller.getQueueStatus(null, request).getBody();

        assertThat(response.getUserId()).isEqualTo(expected);
        verify(queueAdmissionRateLimiter).recordAnonymousClientIdAndAssertAllowed(
                "203.0.113.20",
                "web-123e4567-e89b-12d3-a456-426614174000"
        );
        verify(queueService).getQueueStatus(expected);
    }

    @Test
    void invalidAnonymousQueueUserHeaderFallsBackToResolvedClientIp() {
        QueueService queueService = mock(QueueService.class);
        ClientIpResolver clientIpResolver = mock(ClientIpResolver.class);
        QueueAdmissionRateLimiter queueAdmissionRateLimiter = mock(QueueAdmissionRateLimiter.class);
        QueueController controller = new QueueController(queueService, clientIpResolver, queueAdmissionRateLimiter);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("X-Queue-User", "  " + "x".repeat(120) + "\nignored  ");

        when(clientIpResolver.resolve(request)).thenReturn("203.0.113.20");
        when(queueService.getQueueStatus("ANON:203.0.113.20"))
                .thenReturn(QueueResponseDto.builder().userId("ANON:203.0.113.20").build());

        QueueResponseDto response = controller.getQueueStatus(null, request).getBody();

        assertThat(response.getUserId()).isEqualTo("ANON:203.0.113.20");
        verifyNoInteractions(queueAdmissionRateLimiter);
        verify(queueService).getQueueStatus("ANON:203.0.113.20");
    }

    @Test
    void authenticatedPrincipalTakesPrecedenceOverAnonymousQueueHeader() {
        QueueService queueService = mock(QueueService.class);
        ClientIpResolver clientIpResolver = mock(ClientIpResolver.class);
        QueueAdmissionRateLimiter queueAdmissionRateLimiter = mock(QueueAdmissionRateLimiter.class);
        QueueController controller = new QueueController(queueService, clientIpResolver, queueAdmissionRateLimiter);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("X-Queue-User", "web-browser-id");
        Principal principal = () -> "member-7";

        when(queueService.joinQueue("member-7"))
                .thenReturn(QueueResponseDto.builder().userId("member-7").build());

        QueueResponseDto response = controller.joinQueue(principal, request).getBody();

        assertThat(response.getUserId()).isEqualTo("member-7");
        verifyNoInteractions(clientIpResolver, queueAdmissionRateLimiter);
        verify(queueService).joinQueue("member-7");
    }
}
