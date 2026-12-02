package community.auth.filter;

import community.auth.jwt.JwtTokenizer;
import community.auth.utils.CustomAuthorityUtils;
import community.member.repository.MemberRepository;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

@SuppressWarnings("unchecked")
class JwtVerificationFilterTest {

    private final JwtVerificationFilter filter = new JwtVerificationFilter(
            mock(JwtTokenizer.class),
            mock(CustomAuthorityUtils.class),
            mock(RedisTemplate.class),
            mock(MemberRepository.class)
    );

    @Test
    void shouldFilterValidBearerHeader() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer access-token");

        assertThat(filter.shouldNotFilter(request)).isFalse();
    }

    @Test
    void shouldIgnoreMalformedBearerHeader() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Beareraccess-token");

        assertThat(filter.shouldNotFilter(request)).isTrue();
    }

    @Test
    void shouldIgnoreEmptyBearerHeader() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer ");

        assertThat(filter.shouldNotFilter(request)).isTrue();
    }
}
