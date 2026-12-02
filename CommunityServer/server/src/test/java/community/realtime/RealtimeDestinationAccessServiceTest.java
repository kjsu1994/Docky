package community.realtime;

import community.chat.repository.ChatRoomMemberRepository;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.game.lasvegas.repository.LasVegasRoomMemberRepository;
import community.game.nothanks.repository.NoThanksRoomMemberRepository;
import community.game.tabletop.entity.TabletopGameCode;
import community.game.tabletop.repository.TabletopGameRoomMemberRepository;
import community.game.video.entity.VideoGameCode;
import community.game.video.repository.VideoGameRoomMemberRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RealtimeDestinationAccessServiceTest {
    private ChatRoomMemberRepository chatRoomMemberRepository;
    private LasVegasRoomMemberRepository lasVegasRoomMemberRepository;
    private NoThanksRoomMemberRepository noThanksRoomMemberRepository;
    private TabletopGameRoomMemberRepository tabletopGameRoomMemberRepository;
    private VideoGameRoomMemberRepository videoGameRoomMemberRepository;
    private RealtimeDestinationAccessService service;

    @BeforeEach
    void setUp() {
        chatRoomMemberRepository = mock(ChatRoomMemberRepository.class);
        lasVegasRoomMemberRepository = mock(LasVegasRoomMemberRepository.class);
        noThanksRoomMemberRepository = mock(NoThanksRoomMemberRepository.class);
        tabletopGameRoomMemberRepository = mock(TabletopGameRoomMemberRepository.class);
        videoGameRoomMemberRepository = mock(VideoGameRoomMemberRepository.class);
        service = new RealtimeDestinationAccessService(
                chatRoomMemberRepository,
                lasVegasRoomMemberRepository,
                noThanksRoomMemberRepository,
                tabletopGameRoomMemberRepository,
                videoGameRoomMemberRepository
        );
    }

    @Test
    void authorizesSupportedSubscribeDestinationsByRoomMembership() {
        when(chatRoomMemberRepository.existsByChatRoomChatRoomIdAndMemberMemberId(10L, 77L)).thenReturn(true);
        when(lasVegasRoomMemberRepository.existsByRoomLasVegasRoomIdAndMemberMemberId(11L, 77L)).thenReturn(true);
        when(noThanksRoomMemberRepository.existsByRoomNoThanksRoomIdAndMemberMemberId(12L, 77L)).thenReturn(true);
        when(tabletopGameRoomMemberRepository.existsByRoomTabletopGameRoomIdAndRoomGameCodeAndMemberMemberId(
                13L,
                TabletopGameCode.CATAN,
                77L
        )).thenReturn(true);
        when(videoGameRoomMemberRepository.existsByRoomVideoGameRoomIdAndRoomGameCodeAndMemberMemberId(
                14L,
                VideoGameCode.ARENA,
                77L
        )).thenReturn(true);

        assertThat(service.isSubscriptionAllowed("/sub/chat/room/10", 77L)).isTrue();
        assertThat(service.isSubscriptionAllowed("/sub/game/las-vegas/room/11", 77L)).isTrue();
        assertThat(service.isSubscriptionAllowed("/sub/game/no-thanks/room/12/chat", 77L)).isTrue();
        assertThat(service.isSubscriptionAllowed("/sub/game/catan/room/13", 77L)).isTrue();
        assertThat(service.isSubscriptionAllowed("/sub/game/video/arena/room/14/signal", 77L)).isTrue();
        assertThat(service.isSubscriptionAllowed("/sub/game/arena/room/14/chat", 77L)).isTrue();
    }

    @Test
    void rejectsUnknownOrUnauthorizedDestinations() {
        assertThat(service.isSubscriptionAllowed("/sub/admin/notifications", 77L)).isFalse();
        assertThat(service.isSubscriptionAllowed("/sub/game/not-a-game/room/1", 77L)).isFalse();
        assertThat(service.isSubscriptionAllowed("/sub/game/arena/room/14", 77L)).isFalse();
        assertThat(service.isSubscriptionAllowed(" /sub/chat/room/10 ", 77L)).isFalse();
        assertThat(service.isSubscriptionAllowed("/sub/game/catan/room/1", 77L)).isFalse();
        assertThat(service.isSendAllowed("/pub/admin/broadcast", 77L)).isFalse();
        assertThat(service.isSendAllowed("/pub/game/not-a-game/room/1/chat", 77L)).isFalse();
    }

    @Test
    void rejectsPublicSpectatorDestinationsUntilSpectatorPolicyExists() {
        assertThat(service.isSubscriptionAllowed("/sub/game/catan/room/1/spectators", 77L)).isFalse();
        assertThat(service.isSubscriptionAllowed("/sub/spectator/game/catan/room/1", 77L)).isFalse();
        assertThat(service.isSubscriptionAllowed("/sub/public/game/catan/room/1", 77L)).isFalse();
        assertThat(service.isSendAllowed("/pub/game/catan/room/1/spectator", 77L)).isFalse();
    }

    @Test
    void authorizesSupportedSendDestinationsByRoomMembership() {
        when(lasVegasRoomMemberRepository.existsByRoomLasVegasRoomIdAndMemberMemberId(11L, 77L)).thenReturn(true);
        when(noThanksRoomMemberRepository.existsByRoomNoThanksRoomIdAndMemberMemberId(12L, 77L)).thenReturn(true);
        when(tabletopGameRoomMemberRepository.existsByRoomTabletopGameRoomIdAndRoomGameCodeAndMemberMemberId(
                13L,
                TabletopGameCode.CATAN,
                77L
        )).thenReturn(true);
        when(videoGameRoomMemberRepository.existsByRoomVideoGameRoomIdAndRoomGameCodeAndMemberMemberId(
                14L,
                VideoGameCode.ARENA,
                77L
        )).thenReturn(true);

        assertThat(service.isSendAllowed("/pub/game/las-vegas/11/action", 77L)).isTrue();
        assertThat(service.isSendAllowed("/pub/game/no-thanks/12/action", 77L)).isTrue();
        assertThat(service.isSendAllowed("/pub/game/catan/room/13/chat", 77L)).isTrue();
        assertThat(service.isSendAllowed("/pub/game/video/arena/room/14/signal", 77L)).isTrue();
        assertThat(service.isSendAllowed("/pub/game/arena/room/14/chat", 77L)).isTrue();
    }

    @Test
    void requireAccessNormalizesValidGameCodeAndRejectsNonMembers() {
        when(tabletopGameRoomMemberRepository.existsByRoomTabletopGameRoomIdAndRoomGameCodeAndMemberMemberId(
                13L,
                TabletopGameCode.CATAN,
                77L
        )).thenReturn(true);

        assertThat(service.requireGameRoomAccess(" CATAN ", 13L, 77L)).isEqualTo("catan");
        assertThatThrownBy(() -> service.requireGameRoomAccess("catan", 99L, 77L))
                .isInstanceOf(BusinessLogicException.class);
    }

    @Test
    void stateAccessRejectsVideoGameCodesOutsideVideoReplayNamespace() {
        when(videoGameRoomMemberRepository.existsByRoomVideoGameRoomIdAndRoomGameCodeAndMemberMemberId(
                14L,
                VideoGameCode.ARENA,
                77L
        )).thenReturn(true);

        assertThat(service.requireGameRoomAccess("arena", 14L, 77L)).isEqualTo("arena");
        assertThatThrownBy(() -> service.requireGameRoomStateAccess("arena", 14L, 77L))
                .isInstanceOf(BusinessLogicException.class)
                .satisfies(ex -> assertThat(((BusinessLogicException) ex).getExceptionCode())
                        .isEqualTo(ExceptionCode.INVALID_INPUT_VALUE));
    }
}
