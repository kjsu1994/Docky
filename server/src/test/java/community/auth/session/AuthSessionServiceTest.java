package community.auth.session;

import community.auth.refreshtoken.RefreshToken;
import community.auth.refreshtoken.RefreshTokenCookieService;
import community.auth.refreshtoken.RefreshTokenHasher;
import community.auth.refreshtoken.RefreshTokenRepository;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.member.entity.Member;
import community.notification.service.MemberNotificationService;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AuthSessionServiceTest {

    @Test
    void logoutOtherSessionsKeepsLegacyCurrentRefreshTokenRecord() {
        RefreshTokenRepository repository = mock(RefreshTokenRepository.class);
        MemberNotificationService notificationService = mock(MemberNotificationService.class);
        AuthSessionService service = new AuthSessionService(repository, new RefreshTokenCookieService(), notificationService);
        Member member = member(7L);
        RefreshToken current = token("legacy-refresh", "current-session");
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Refresh", "legacy-refresh");
        when(repository.findByRefreshToken(RefreshTokenHasher.hash("legacy-refresh"))).thenReturn(Optional.empty());
        when(repository.findByRefreshToken("legacy-refresh")).thenReturn(Optional.of(current));
        when(repository.revokeActiveTokensExcept(eq(7L), eq("legacy-refresh"), any(LocalDateTime.class))).thenReturn(2);

        AuthSessionDto.SessionMutationResponse response = service.logoutOtherSessions(member, request);

        assertThat(response.isChanged()).isTrue();
        assertThat(response.getRevokedCount()).isEqualTo(2);
        verify(repository).revokeActiveTokensExcept(eq(7L), eq("legacy-refresh"), any(LocalDateTime.class));
        verify(notificationService).createNotification(eq(7L), eq("SECURITY"), eq("INFO"), any(), any(), eq("/app/mypage"), eq(null));
    }

    @Test
    void revokeSessionRejectsCurrentSession() {
        RefreshTokenRepository repository = mock(RefreshTokenRepository.class);
        AuthSessionService service = new AuthSessionService(repository, new RefreshTokenCookieService(), mock(MemberNotificationService.class));
        Member member = member(7L);
        String rawRefreshToken = "current-refresh";
        RefreshToken current = token(RefreshTokenHasher.hash(rawRefreshToken), "current-session");
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Refresh", "Bearer " + rawRefreshToken);
        when(repository.findByRefreshToken(RefreshTokenHasher.hash(rawRefreshToken))).thenReturn(Optional.of(current));
        when(repository.findByMemberIdAndSessionIdAndRevokedAtIsNull(7L, "current-session"))
                .thenReturn(Optional.of(current));

        assertThatThrownBy(() -> service.revokeSession(member, "current-session", request))
                .isInstanceOfSatisfying(BusinessLogicException.class, exception ->
                        assertThat(exception.getExceptionCode()).isEqualTo(ExceptionCode.INVALID_INPUT_VALUE));

        verify(repository, never()).save(any());
    }

    @Test
    void listSessionsMarksCurrentFromStoredRefreshTokenValue() {
        RefreshTokenRepository repository = mock(RefreshTokenRepository.class);
        AuthSessionService service = new AuthSessionService(repository, new RefreshTokenCookieService(), mock(MemberNotificationService.class));
        Member member = member(7L);
        RefreshToken current = token("legacy-refresh", "current-session");
        RefreshToken other = token("other-refresh", "other-session");
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Refresh", "legacy-refresh");
        when(repository.findByRefreshToken(RefreshTokenHasher.hash("legacy-refresh"))).thenReturn(Optional.empty());
        when(repository.findByRefreshToken("legacy-refresh")).thenReturn(Optional.of(current));
        when(repository.findByMemberIdAndRevokedAtIsNullOrderByLastUsedAtDescRefreshTokenIdDesc(7L))
                .thenReturn(List.of(current, other));

        AuthSessionDto.SessionListResponse response = service.listSessions(member, request);

        assertThat(response.getSessions()).hasSize(2);
        assertThat(response.getSessions().get(0).isCurrent()).isTrue();
        assertThat(response.getSessions().get(1).isCurrent()).isFalse();
    }

    private Member member(long memberId) {
        Member member = new Member();
        member.setMemberId(memberId);
        return member;
    }

    private RefreshToken token(String refreshToken, String sessionId) {
        RefreshToken token = new RefreshToken();
        token.setRefreshToken(refreshToken);
        token.setSessionId(sessionId);
        token.setRemember(true);
        token.setDeviceLabel("Test browser");
        token.setCreatedAt(LocalDateTime.now().minusHours(1));
        token.setLastUsedAt(LocalDateTime.now());
        token.setExpiresAt(LocalDateTime.now().plusHours(1));
        return token;
    }
}
