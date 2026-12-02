package community.stats.filter;

import community.common.web.ClientIpResolver;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.SetOperations;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import javax.servlet.FilterChain;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class VisitorTrackingFilterTest {

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void anonymousVisitorUsesResolvedClientIp() throws Exception {
        @SuppressWarnings("unchecked")
        RedisTemplate<String, String> redisTemplate = mock(RedisTemplate.class);
        @SuppressWarnings("unchecked")
        SetOperations<String, String> setOperations = mock(SetOperations.class);
        ClientIpResolver clientIpResolver = mock(ClientIpResolver.class);
        VisitorTrackingFilter filter = new VisitorTrackingFilter(redisTemplate, clientIpResolver);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/boards/free");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        when(redisTemplate.opsForSet()).thenReturn(setOperations);
        when(clientIpResolver.resolve(request)).thenReturn("203.0.113.31");
        when(setOperations.add(startsWith("stats:visitors:"), eq("ANON:203.0.113.31"))).thenReturn(1L);

        filter.doFilter(request, response, chain);

        verify(setOperations).add(startsWith("stats:visitors:"), eq("ANON:203.0.113.31"));
        verify(redisTemplate).expire(startsWith("stats:visitors:"), eq(Duration.ofDays(2)));
        verify(chain).doFilter(request, response);
    }

    @Test
    void repeatedVisitorWritesRedisOnceWithinLocalSuppressionWindow() throws Exception {
        @SuppressWarnings("unchecked")
        RedisTemplate<String, String> redisTemplate = mock(RedisTemplate.class);
        @SuppressWarnings("unchecked")
        SetOperations<String, String> setOperations = mock(SetOperations.class);
        ClientIpResolver clientIpResolver = mock(ClientIpResolver.class);
        VisitorTrackingFilter filter = new VisitorTrackingFilter(redisTemplate, clientIpResolver);
        MockHttpServletRequest firstRequest = new MockHttpServletRequest("GET", "/stats/summary");
        MockHttpServletRequest secondRequest = new MockHttpServletRequest("GET", "/boards");
        MockHttpServletResponse firstResponse = new MockHttpServletResponse();
        MockHttpServletResponse secondResponse = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        when(redisTemplate.opsForSet()).thenReturn(setOperations);
        when(clientIpResolver.resolve(firstRequest)).thenReturn("203.0.113.31");
        when(clientIpResolver.resolve(secondRequest)).thenReturn("203.0.113.31");
        when(setOperations.add(startsWith("stats:visitors:"), eq("ANON:203.0.113.31"))).thenReturn(1L);

        filter.doFilter(firstRequest, firstResponse, chain);
        filter.doFilter(secondRequest, secondResponse, chain);

        verify(setOperations, times(1)).add(startsWith("stats:visitors:"), eq("ANON:203.0.113.31"));
        verify(redisTemplate, times(1)).expire(startsWith("stats:visitors:"), eq(Duration.ofDays(2)));
        verify(chain, times(2)).doFilter(any(), any());
    }

    @Test
    void redisFailureReleasesLocalReservationForNextRequest() throws Exception {
        @SuppressWarnings("unchecked")
        RedisTemplate<String, String> redisTemplate = mock(RedisTemplate.class);
        @SuppressWarnings("unchecked")
        SetOperations<String, String> setOperations = mock(SetOperations.class);
        ClientIpResolver clientIpResolver = mock(ClientIpResolver.class);
        VisitorTrackingFilter filter = new VisitorTrackingFilter(redisTemplate, clientIpResolver);
        MockHttpServletRequest firstRequest = new MockHttpServletRequest("GET", "/stats/dashboard");
        MockHttpServletRequest secondRequest = new MockHttpServletRequest("GET", "/boards/latest");
        MockHttpServletResponse firstResponse = new MockHttpServletResponse();
        MockHttpServletResponse secondResponse = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        when(redisTemplate.opsForSet()).thenReturn(setOperations);
        when(clientIpResolver.resolve(firstRequest)).thenReturn("203.0.113.31");
        when(clientIpResolver.resolve(secondRequest)).thenReturn("203.0.113.31");
        when(setOperations.add(startsWith("stats:visitors:"), eq("ANON:203.0.113.31")))
                .thenThrow(new RuntimeException("redis down"))
                .thenReturn(1L);

        filter.doFilter(firstRequest, firstResponse, chain);
        filter.doFilter(secondRequest, secondResponse, chain);

        verify(setOperations, times(2)).add(startsWith("stats:visitors:"), eq("ANON:203.0.113.31"));
        verify(redisTemplate, times(1)).expire(startsWith("stats:visitors:"), eq(Duration.ofDays(2)));
        verify(chain, times(2)).doFilter(any(), any());
    }

    @Test
    @SuppressWarnings("unchecked")
    void expiredLocalSuppressionEntriesArePrunedPeriodically() throws Exception {
        RedisTemplate<String, String> redisTemplate = mock(RedisTemplate.class);
        SetOperations<String, String> setOperations = mock(SetOperations.class);
        ClientIpResolver clientIpResolver = mock(ClientIpResolver.class);
        VisitorTrackingFilter filter = new VisitorTrackingFilter(redisTemplate, clientIpResolver);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/stats/dashboard");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);
        Map<String, Long> recentVisitorWrites = (Map<String, Long>) ReflectionTestUtils.getField(filter, "recentVisitorWrites");

        assertThat(recentVisitorWrites).isNotNull();
        recentVisitorWrites.put("stats:visitors:20000101:ANON:expired", System.currentTimeMillis() - 1L);
        when(redisTemplate.opsForSet()).thenReturn(setOperations);
        when(clientIpResolver.resolve(request)).thenReturn("203.0.113.31");
        when(setOperations.add(startsWith("stats:visitors:"), eq("ANON:203.0.113.31"))).thenReturn(1L);

        filter.doFilter(request, response, chain);

        assertThat(recentVisitorWrites).doesNotContainKey("stats:visitors:20000101:ANON:expired");
        verify(setOperations).add(startsWith("stats:visitors:"), eq("ANON:203.0.113.31"));
        verify(chain).doFilter(request, response);
    }

    @Test
    void parallelRepeatedVisitorWritesReserveBeforeRedisWrite() throws Exception {
        @SuppressWarnings("unchecked")
        RedisTemplate<String, String> redisTemplate = mock(RedisTemplate.class);
        @SuppressWarnings("unchecked")
        SetOperations<String, String> setOperations = mock(SetOperations.class);
        ClientIpResolver clientIpResolver = mock(ClientIpResolver.class);
        VisitorTrackingFilter filter = new VisitorTrackingFilter(redisTemplate, clientIpResolver);
        MockHttpServletRequest firstRequest = new MockHttpServletRequest("GET", "/stats/dashboard");
        MockHttpServletRequest secondRequest = new MockHttpServletRequest("GET", "/boards/latest");
        MockHttpServletResponse firstResponse = new MockHttpServletResponse();
        MockHttpServletResponse secondResponse = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);
        CountDownLatch redisAddStarted = new CountDownLatch(1);
        CountDownLatch releaseRedisAdd = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);

        when(redisTemplate.opsForSet()).thenReturn(setOperations);
        when(clientIpResolver.resolve(firstRequest)).thenReturn("203.0.113.31");
        when(clientIpResolver.resolve(secondRequest)).thenReturn("203.0.113.31");
        when(setOperations.add(startsWith("stats:visitors:"), eq("ANON:203.0.113.31")))
                .thenAnswer(invocation -> {
                    redisAddStarted.countDown();
                    assertThat(releaseRedisAdd.await(2, TimeUnit.SECONDS)).isTrue();
                    return 1L;
        });

        try {
            Future<?> first = executor.submit(() -> {
                filter.doFilter(firstRequest, firstResponse, chain);
                return null;
            });
            assertThat(redisAddStarted.await(1, TimeUnit.SECONDS)).isTrue();

            Future<?> second = executor.submit(() -> {
                filter.doFilter(secondRequest, secondResponse, chain);
                return null;
            });
            second.get(500, TimeUnit.MILLISECONDS);

            releaseRedisAdd.countDown();
            first.get(1, TimeUnit.SECONDS);
        } finally {
            releaseRedisAdd.countDown();
            executor.shutdownNow();
        }

        verify(setOperations, times(1)).add(startsWith("stats:visitors:"), eq("ANON:203.0.113.31"));
        verify(redisTemplate, times(1)).expire(startsWith("stats:visitors:"), eq(Duration.ofDays(2)));
        verify(chain, times(2)).doFilter(any(), any());
    }

    @Test
    void operationalDocumentationAnalyticsAndStreamingAssetPathsAreNotCountedAsVisitors() throws Exception {
        @SuppressWarnings("unchecked")
        RedisTemplate<String, String> redisTemplate = mock(RedisTemplate.class);
        ClientIpResolver clientIpResolver = mock(ClientIpResolver.class);
        VisitorTrackingFilter filter = new VisitorTrackingFilter(redisTemplate, clientIpResolver);
        FilterChain chain = mock(FilterChain.class);

        for (String path : List.of(
                "/actuator/health",
                "/swagger-ui/index.html",
                "/v3/api-docs",
                "/webjars/swagger-ui.css",
                "/favicon.ico",
                "/banners/events",
                "/streaming/videos/10/playlist.m3u8",
                "/streaming/videos/10/hls/index.m3u8",
                "/streaming/videos/10/hls/segment-001.ts",
                "/streaming/videos/10/thumbnail"
        )) {
            String method = "/banners/events".equals(path) ? "POST" : "GET";
            MockHttpServletRequest request = new MockHttpServletRequest(method, path);
            MockHttpServletResponse response = new MockHttpServletResponse();

            filter.doFilter(request, response, chain);
        }

        verifyNoInteractions(redisTemplate, clientIpResolver);
        verify(chain, times(10)).doFilter(any(), any());
    }
}
