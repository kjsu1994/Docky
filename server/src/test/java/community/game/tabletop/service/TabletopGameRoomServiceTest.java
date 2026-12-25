package community.game.tabletop.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import community.chat.entity.ChatRoom;
import community.chat.repository.ChatRoomMemberRepository;
import community.chat.service.ChatService;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.game.chat.service.GameRoomChatService;
import community.game.tabletop.dto.TabletopGameRoomDto;
import community.game.tabletop.entity.TabletopGameCode;
import community.game.tabletop.entity.TabletopGameRoom;
import community.game.tabletop.entity.TabletopGameRoomMember;
import community.game.tabletop.entity.TabletopGameVariant;
import community.game.tabletop.repository.TabletopGameRoomMemberRepository;
import community.game.tabletop.repository.TabletopGameRoomRepository;
import community.member.entity.Member;
import community.member.service.LevelService;
import community.member.service.MemberService;
import community.realtime.RealtimeFanoutPublisher;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class TabletopGameRoomServiceTest {

    private final TabletopGameRoomRepository roomRepository = mock(TabletopGameRoomRepository.class);
    private final TabletopGameRoomMemberRepository roomMemberRepository = mock(TabletopGameRoomMemberRepository.class);
    private final MemberService memberService = mock(MemberService.class);
    private final ChatRoomMemberRepository chatRoomMemberRepository = mock(ChatRoomMemberRepository.class);
    private final ChatService chatService = mock(ChatService.class);
    private final GameRoomChatService gameRoomChatService = mock(GameRoomChatService.class);
    private final RealtimeFanoutPublisher realtimeFanoutPublisher = mock(RealtimeFanoutPublisher.class);
    private final TabletopGameRoomService service = new TabletopGameRoomService(
            roomRepository,
            roomMemberRepository,
            memberService,
            chatRoomMemberRepository,
            chatService,
            gameRoomChatService,
            realtimeFanoutPublisher,
            mock(LevelService.class),
            new ObjectMapper(),
            new BlokusRules(),
            new MaheRules(),
            new DalmutiRules(),
            new CatanRules(),
            new CitadelsRules(),
            new SixNimmtRules(),
            new TelestrationsRules(),
            new MafiaRules(),
            new PokerRules(),
            new SplendorRules()
    );

    @Test
    void listWaitingRoomsUsesBoundedRecentQuery() {
        TabletopGameRoom room = waitingTabletopRoom(TabletopGameCode.CATAN, TabletopGameVariant.CATAN_BASE);
        setRoomIdUnchecked(room, 10L);
        PageRequest firstFifty = PageRequest.of(0, 50);
        when(roomRepository.findByGameCodeAndRoomStatusOrderByCreatedAtDescTabletopGameRoomIdDesc(
                TabletopGameCode.CATAN,
                TabletopGameRoom.RoomStatus.WAITING,
                firstFifty
        )).thenReturn(List.of(room));
        when(roomMemberRepository.findByRoomTabletopGameRoomIdOrderBySeatNoAsc(10L)).thenReturn(List.of());

        List<TabletopGameRoomDto.RoomSummary> rooms = service.listWaitingRooms("catan");

        assertThat(rooms).hasSize(1);
        verify(roomRepository).findByGameCodeAndRoomStatusOrderByCreatedAtDescTabletopGameRoomIdDesc(
                TabletopGameCode.CATAN,
                TabletopGameRoom.RoomStatus.WAITING,
                firstFifty
        );
    }

    @Test
    void listMyActiveRoomsUsesBoundedRecentMembershipQueryPerGame() {
        Member member = memberEntity(100L);
        TabletopGameRoom room = tabletopRoom(
                TabletopGameCode.CATAN,
                TabletopGameVariant.CATAN_BASE,
                TabletopGameRoom.RoomStatus.FINISHED
        );
        setRoomIdUnchecked(room, 10L);
        TabletopGameRoomMember membership = TabletopGameRoomMember.builder()
                .room(room)
                .member(member)
                .seatNo(1)
                .ready(false)
                .build();
        List<TabletopGameRoom.RoomStatus> statuses = List.of(
                TabletopGameRoom.RoomStatus.WAITING,
                TabletopGameRoom.RoomStatus.PLAYING,
                TabletopGameRoom.RoomStatus.FINISHED
        );
        PageRequest firstTwenty = PageRequest.of(0, 20);
        when(memberService.loginMemberFindByToken()).thenReturn(member);
        when(roomMemberRepository.findByMemberMemberIdAndRoomGameCodeAndRoomRoomStatusInOrderByModifiedAtDescTabletopGameRoomMemberIdDesc(
                100L,
                TabletopGameCode.CATAN,
                statuses,
                firstTwenty
        )).thenReturn(List.of(membership));
        when(roomMemberRepository.findByRoomTabletopGameRoomIdOrderBySeatNoAsc(10L)).thenReturn(List.of(membership));

        List<TabletopGameRoomDto.RoomSummary> rooms = service.listMyActiveRooms("catan");

        assertThat(rooms).hasSize(1);
        verify(roomMemberRepository).findByMemberMemberIdAndRoomGameCodeAndRoomRoomStatusInOrderByModifiedAtDescTabletopGameRoomMemberIdDesc(
                100L,
                TabletopGameCode.CATAN,
                statuses,
                firstTwenty
        );
    }

    @Test
    void nextAvailableSeatNoFillsTheLowestOpenSeat() {
        List<TabletopGameRoomMember> members = List.of(member(1), member(3), member(4));

        int seatNo = service.nextAvailableSeatNo(members, 4);

        assertThat(seatNo).isEqualTo(2);
    }

    @Test
    void normalizeSeatNosCompactsRemainingMembersBeforeGameStart() {
        List<TabletopGameRoomMember> members = new ArrayList<>(List.of(member(2), member(4), member(5)));

        service.normalizeSeatNos(members);

        assertThat(members).extracting(TabletopGameRoomMember::getSeatNo).containsExactly(1, 2, 3);
        verify(roomMemberRepository).saveAll(members);
    }

    @Test
    void requireRoomMemberReturnsTheMemberWhenPresent() {
        TabletopGameRoomMember member = member(2);
        when(roomMemberRepository.findByRoomTabletopGameRoomIdAndMemberMemberId(10L, 20L))
                .thenReturn(Optional.of(member));

        TabletopGameRoomMember result = service.requireRoomMember(10L, 20L);

        assertThat(result).isSameAs(member);
    }

    @Test
    void requireRoomMemberRejectsNonParticipants() {
        when(roomMemberRepository.findByRoomTabletopGameRoomIdAndMemberMemberId(10L, 99L))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.requireRoomMember(10L, 99L))
                .isInstanceOf(BusinessLogicException.class)
                .extracting("exceptionCode")
                .isEqualTo(ExceptionCode.ACCESS_DENIED);
    }

    @Test
    void createRoomCreatesHostSeatAndSelectedVariant() {
        Member host = memberEntity(100L);
        List<TabletopGameRoomMember> savedMembers = new ArrayList<>();
        when(memberService.loginMemberFindByToken()).thenReturn(host);
        when(roomRepository.save(any(TabletopGameRoom.class))).thenAnswer(invocation -> {
            TabletopGameRoom room = invocation.getArgument(0);
            setRoomIdUnchecked(room, 10L);
            return room;
        });
        when(roomMemberRepository.save(any(TabletopGameRoomMember.class))).thenAnswer(invocation -> {
            TabletopGameRoomMember saved = invocation.getArgument(0);
            savedMembers.add(saved);
            return saved;
        });
        when(roomMemberRepository.findByRoomTabletopGameRoomIdOrderBySeatNoAsc(10L)).thenAnswer(invocation -> savedMembers);

        TabletopGameRoomDto.RoomSummary result = service.createRoom(
                "catan",
                new TabletopGameRoomDto.CreateRequest("테스트 카탄", "FIVE_SIX", 45)
        );

        assertThat(result.getRoomId()).isEqualTo(10L);
        assertThat(result.getGameCode()).isEqualTo("catan");
        assertThat(result.getVariantCode()).isEqualTo("FIVE_SIX");
        assertThat(result.getTitle()).isEqualTo("테스트 카탄");
        assertThat(result.getRoomCode()).hasSize(8).isUpperCase();
        assertThat(result.getChatRoomId()).isZero();
        assertThat(result.getMinPlayers()).isEqualTo(5);
        assertThat(result.getMaxPlayers()).isEqualTo(6);
        assertThat(result.getTurnTimeSeconds()).isEqualTo(45);
        assertThat(result.getPlayers())
                .singleElement()
                .satisfies(player -> {
                    assertThat(player.getMemberId()).isEqualTo(100L);
                    assertThat(player.getSeatNo()).isEqualTo(1);
                    assertThat(player.getReady()).isFalse();
                });
    }

    @Test
    void joinRoomByCodeNormalizesCodeAndFillsLowestOpenSeat() {
        TabletopGameRoom room = waitingTabletopRoom(TabletopGameCode.CATAN, TabletopGameVariant.CATAN_BASE);
        setRoomIdUnchecked(room, 10L);
        Member joiner = memberEntity(200L);
        List<TabletopGameRoomMember> members = new ArrayList<>(List.of(
                member(1, 100L, false),
                member(3, 300L, true)
        ));
        when(memberService.loginMemberFindByToken()).thenReturn(joiner);
        when(roomRepository.findByGameCodeAndRoomCode(TabletopGameCode.CATAN, "ROOMCODE")).thenReturn(Optional.of(room));
        when(roomRepository.findById(10L)).thenReturn(Optional.of(room));
        when(roomMemberRepository.findByRoomTabletopGameRoomIdOrderBySeatNoAsc(10L)).thenAnswer(invocation -> members.stream()
                .sorted((left, right) -> Integer.compare(left.getSeatNo(), right.getSeatNo()))
                .toList());
        when(roomMemberRepository.existsByRoomTabletopGameRoomIdAndMemberMemberId(10L, 200L)).thenReturn(false);
        when(roomMemberRepository.save(any(TabletopGameRoomMember.class))).thenAnswer(invocation -> {
            TabletopGameRoomMember saved = invocation.getArgument(0);
            members.add(saved);
            return saved;
        });

        TabletopGameRoomDto.RoomSummary result = service.joinRoomByCode(
                "catan",
                new TabletopGameRoomDto.JoinByCodeRequest(" roomcode ")
        );

        assertThat(result.getPlayers()).extracting(TabletopGameRoomDto.PlayerSummary::getSeatNo).containsExactly(1, 2, 3);
        assertThat(result.getPlayers()).extracting(TabletopGameRoomDto.PlayerSummary::getMemberId).containsExactly(100L, 200L, 300L);
        assertThat(members).filteredOn(member -> member.getMember().getMemberId() == 200L)
                .singleElement()
                .satisfies(member -> {
                    assertThat(member.getSeatNo()).isEqualTo(2);
                    assertThat(member.isReady()).isFalse();
                });
        verify(realtimeFanoutPublisher).convertAndSend(any(String.class), any(TabletopGameRoomDto.StatePayload.class));
    }

    @Test
    void toggleReadyFlipsParticipantReadyStateAndBroadcasts() {
        TabletopGameRoom room = waitingTabletopRoom(TabletopGameCode.BLOKUS, TabletopGameVariant.BLOKUS_DUO);
        setRoomIdUnchecked(room, 10L);
        Member guest = memberEntity(200L);
        TabletopGameRoomMember guestMember = member(2, 200L, false);
        List<TabletopGameRoomMember> members = List.of(member(1, 100L, false), guestMember);
        when(memberService.loginMemberFindByToken()).thenReturn(guest);
        when(roomRepository.findById(10L)).thenReturn(Optional.of(room));
        when(roomMemberRepository.findByRoomTabletopGameRoomIdAndMemberMemberId(10L, 200L))
                .thenReturn(Optional.of(guestMember));
        when(roomMemberRepository.findByRoomTabletopGameRoomIdOrderBySeatNoAsc(10L)).thenReturn(members);

        service.toggleReady("blokus", 10L);

        assertThat(guestMember.isReady()).isTrue();
        verify(roomMemberRepository).save(guestMember);
        verify(realtimeFanoutPublisher).convertAndSend(any(String.class), any(TabletopGameRoomDto.StatePayload.class));
    }

    @Test
    void getStateRejectsNonParticipant() {
        TabletopGameRoom room = tabletopRoom(TabletopGameCode.MAHE, TabletopGameVariant.MAHE_BASE);
        setRoomIdUnchecked(room, 10L);
        Member stranger = memberEntity(999L);
        when(memberService.loginMemberFindByToken()).thenReturn(stranger);
        when(roomRepository.findById(10L)).thenReturn(Optional.of(room));
        when(roomMemberRepository.findByRoomTabletopGameRoomIdAndMemberMemberId(10L, 999L))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getState("mahe", 10L))
                .isInstanceOf(BusinessLogicException.class)
                .extracting("exceptionCode")
                .isEqualTo(ExceptionCode.ACCESS_DENIED);
    }

    @Test
    void cleanupInactiveRoomsDeletesRoomMembersBeforeRooms() {
        TabletopGameRoom room = waitingTabletopRoom(TabletopGameCode.BLOKUS, TabletopGameVariant.BLOKUS_DUO);
        setRoomIdUnchecked(room, 10L);
        LocalDateTime cutoff = LocalDateTime.of(2026, 5, 31, 0, 0);
        List<TabletopGameRoom.RoomStatus> cleanupStatuses = List.of(
                TabletopGameRoom.RoomStatus.WAITING,
                TabletopGameRoom.RoomStatus.PLAYING,
                TabletopGameRoom.RoomStatus.FINISHED,
                TabletopGameRoom.RoomStatus.CANCELLED
        );
        PageRequest cleanupBatch = PageRequest.of(0, 100);
        when(roomRepository.findInactiveRooms(eq(cutoff), eq(cleanupStatuses), eq(cleanupBatch))).thenReturn(List.of(room));

        int deletedCount = service.cleanupInactiveRooms(cutoff);

        assertThat(deletedCount).isEqualTo(1);
        InOrder inOrder = inOrder(roomMemberRepository, chatRoomMemberRepository, chatService, gameRoomChatService, roomRepository);
        inOrder.verify(roomRepository).findInactiveRooms(cutoff, cleanupStatuses, cleanupBatch);
        inOrder.verify(roomMemberRepository).deleteByRoomTabletopGameRoomId(10L);
        inOrder.verify(chatRoomMemberRepository).deleteByChatRoomChatRoomId(1L);
        inOrder.verify(chatService).releaseTopicIfRoomUnused(1L);
        inOrder.verify(gameRoomChatService).clearRoom("blokus", 10L);
        inOrder.verify(roomRepository).deleteAll(List.of(room));
    }

    @Test
    void findActiveRoomsForMemberAutoExpiresInactivePlayingRoomOver24Hours() {
        TabletopGameRoom stalePlaying = waitingTabletopRoom(TabletopGameCode.BLOKUS, TabletopGameVariant.BLOKUS_DUO);
        stalePlaying.markStarted();
        setRoomIdUnchecked(stalePlaying, 77L);
        org.springframework.test.util.ReflectionTestUtils.setField(
                stalePlaying,
                "lastActivityAt",
                LocalDateTime.now().minusHours(25)
        );

        TabletopGameRoom freshPlaying = waitingTabletopRoom(TabletopGameCode.CATAN, TabletopGameVariant.CATAN_BASE);
        freshPlaying.markStarted();
        setRoomIdUnchecked(freshPlaying, 78L);

        TabletopGameRoomMember staleMembership = TabletopGameRoomMember.builder()
                .room(stalePlaying)
                .member(memberEntity(100L))
                .seatNo(1)
                .ready(true)
                .build();
        TabletopGameRoomMember freshMembership = TabletopGameRoomMember.builder()
                .room(freshPlaying)
                .member(memberEntity(100L))
                .seatNo(1)
                .ready(true)
                .build();

        when(roomMemberRepository.findByMemberMemberIdAndRoomRoomStatusInOrderByModifiedAtDescTabletopGameRoomMemberIdDesc(
                eq(100L), any(), any()
        )).thenReturn(List.of(staleMembership, freshMembership));

        List<TabletopGameRoom> active = service.findActiveRoomsForMember(100L);

        assertThat(active).containsExactly(freshPlaying);
        verify(roomMemberRepository).deleteByRoomTabletopGameRoomId(77L);
        verify(roomRepository).deleteAll(List.of(stalePlaying));
    }

    @Test
    void leaveLastMemberReleasesChatTopicBeforeDeletingRoom() {
        TabletopGameRoom room = waitingTabletopRoom(TabletopGameCode.CATAN, TabletopGameVariant.CATAN_BASE);
        setRoomIdUnchecked(room, 10L);
        Member host = memberEntity(100L);
        TabletopGameRoomMember membership = member(1, 100L, false);
        when(memberService.loginMemberFindByToken()).thenReturn(host);
        when(roomRepository.findById(10L)).thenReturn(Optional.of(room));
        when(roomMemberRepository.findByRoomTabletopGameRoomIdAndMemberMemberId(10L, 100L))
                .thenReturn(Optional.of(membership));
        when(roomMemberRepository.findByRoomTabletopGameRoomIdOrderBySeatNoAsc(10L)).thenReturn(List.of());

        service.leaveRoom("catan", 10L);

        verify(chatService).releaseTopicIfRoomUnused(1L);
        verify(gameRoomChatService).clearRoom("catan", 10L);
        verify(roomRepository).delete(room);
    }

    @Test
    void listCatanVariantsIncludesBaseGameAndOfficialExpansionChoices() {
        List<TabletopGameRoomDto.VariantSummary> variants = service.listVariants("catan");

        assertThat(variants)
                .extracting(TabletopGameRoomDto.VariantSummary::getCode)
                .containsExactly(
                        "BASE",
                        "FIVE_SIX",
                        "SEAFARERS",
                        "SEAFARERS_FOUR_ISLANDS",
                        "SEAFARERS_FOG_ISLANDS",
                        "SEAFARERS_THROUGH_DESERT",
                        "SEAFARERS_FORGOTTEN_TRIBE",
                        "SEAFARERS_CLOTH",
                        "CITIES_KNIGHTS",
                        "TRADERS_BARBARIANS",
                        "TRADERS_BARBARIANS_FIVE_SIX",
                        "TRADERS_BARBARIANS_FRIENDLY_ROBBER",
                        "TRADERS_BARBARIANS_FISHERMEN",
                        "TRADERS_BARBARIANS_RIVERS",
                        "TRADERS_BARBARIANS_CARAVANS",
                        "TRADERS_BARBARIANS_BARBARIAN_ATTACK",
                        "EXPLORERS_PIRATES"
                );
        assertThat(variants)
                .filteredOn(variant -> "BASE".equals(variant.getCode()))
                .singleElement()
                .satisfies(variant -> {
                    assertThat(variant.getDisplayName()).isEqualTo("본게임");
                    assertThat(variant.getExpansion()).isFalse();
                    assertThat(variant.getMinPlayers()).isEqualTo(3);
                    assertThat(variant.getMaxPlayers()).isEqualTo(4);
                    assertThat(variant.getFeatureTags()).containsExactly("3~4인", "승점 10점", "기본 섬");
                });
        assertThat(variants)
                .filteredOn(variant -> "FIVE_SIX".equals(variant.getCode()))
                .singleElement()
                .satisfies(variant -> {
                    assertThat(variant.getExpansion()).isTrue();
                    assertThat(variant.getMinPlayers()).isEqualTo(5);
                    assertThat(variant.getMaxPlayers()).isEqualTo(6);
                    assertThat(variant.getFeatureTags()).containsExactly("5~6인", "카타니안 1/2", "확장 보드");
                });
    }

    @Test
    void listBlokusVariantsIncludesOfficialModesAndPlayerConstraints() {
        List<TabletopGameRoomDto.VariantSummary> variants = service.listVariants("blokus");

        assertThat(variants)
                .extracting(TabletopGameRoomDto.VariantSummary::getCode)
                .containsExactly("BASE", "DUO", "TWO_PLAYER", "THREE_PLAYER", "TEAM");
        assertThat(variants)
                .filteredOn(variant -> "DUO".equals(variant.getCode()))
                .singleElement()
                .satisfies(variant -> {
                    assertThat(variant.getDisplayName()).isEqualTo("듀오");
                    assertThat(variant.getExpansion()).isTrue();
                    assertThat(variant.getMinPlayers()).isEqualTo(2);
                    assertThat(variant.getMaxPlayers()).isEqualTo(2);
                    assertThat(variant.getFeatureTags()).containsExactly("14x14", "2인 전용", "중앙 시작점");
                });
        assertThat(variants)
                .filteredOn(variant -> "TEAM".equals(variant.getCode()))
                .singleElement()
                .satisfies(variant -> {
                    assertThat(variant.getExpansion()).isFalse();
                    assertThat(variant.getMinPlayers()).isEqualTo(4);
                    assertThat(variant.getMaxPlayers()).isEqualTo(4);
                    assertThat(variant.getFeatureTags()).containsExactly("2대2", "마주 보는 색", "팀 점수");
                });
    }

    @Test
    void listMaheVariantsIncludesBaseGamePlayerRangeAndFeatureTags() {
        List<TabletopGameRoomDto.VariantSummary> variants = service.listVariants("mahe");

        assertThat(variants)
                .singleElement()
                .satisfies(variant -> {
                    assertThat(variant.getCode()).isEqualTo("BASE");
                    assertThat(variant.getDisplayName()).isEqualTo("본게임");
                    assertThat(variant.getExpansion()).isFalse();
                    assertThat(variant.getMinPlayers()).isEqualTo(2);
                    assertThat(variant.getMaxPlayers()).isEqualTo(7);
                    assertThat(variant.getFeatureTags()).containsExactly("2~7인", "거북이 업기", "알 카드");
                });
    }

    @Test
    void listDalmutiVariantsIncludesOfficialOptionalRulesAndPlayerConstraints() {
        List<TabletopGameRoomDto.VariantSummary> variants = service.listVariants("dalmuti");

        assertThat(variants)
                .extracting(TabletopGameRoomDto.VariantSummary::getCode)
                .containsExactly("BASE", "STRIPPED_DECK", "FIRST_DEAL_REVOLUTION");
        assertThat(variants)
                .filteredOn(variant -> "STRIPPED_DECK".equals(variant.getCode()))
                .singleElement()
                .satisfies(variant -> {
                    assertThat(variant.getExpansion()).isTrue();
                    assertThat(variant.getMinPlayers()).isEqualTo(4);
                    assertThat(variant.getMaxPlayers()).isEqualTo(5);
                    assertThat(variant.getFeatureTags()).containsExactly("4~5인", "낮은 계급 제외", "빠른 손패");
                });
        assertThat(variants)
                .filteredOn(variant -> "FIRST_DEAL_REVOLUTION".equals(variant.getCode()))
                .singleElement()
                .satisfies(variant -> {
                    assertThat(variant.getExpansion()).isTrue();
                    assertThat(variant.getMinPlayers()).isEqualTo(4);
                    assertThat(variant.getMaxPlayers()).isEqualTo(8);
                    assertThat(variant.getFeatureTags()).containsExactly("첫 손 세금 없음", "혁명 선택", "공식 선택 규칙");
                });
    }

    @Test
    void updateSettingsRejectsVariantWhenCurrentPlayersExceedTheNewMaximum() {
        TabletopGameRoom room = waitingTabletopRoom(TabletopGameCode.BLOKUS, TabletopGameVariant.BLOKUS_BASE);
        setRoomIdUnchecked(room, 10L);
        Member host = memberEntity(100L);
        List<TabletopGameRoomMember> members = List.of(
                member(1, 100L, false),
                member(2, 200L, false),
                member(3, 300L, false)
        );
        when(memberService.loginMemberFindByToken()).thenReturn(host);
        when(roomRepository.findById(10L)).thenReturn(Optional.of(room));
        when(roomMemberRepository.findByRoomTabletopGameRoomIdOrderBySeatNoAsc(10L)).thenReturn(members);

        assertThatThrownBy(() -> service.updateSettings(
                "blokus",
                10L,
                new TabletopGameRoomDto.UpdateSettingsRequest("DUO", 30)
        ))
                .isInstanceOf(BusinessLogicException.class)
                .extracting("exceptionCode")
                .isEqualTo(ExceptionCode.INVALID_INPUT_VALUE);

        assertThat(room.getVariantCode()).isEqualTo(TabletopGameVariant.BLOKUS_BASE);
        assertThat(room.getMinPlayers()).isEqualTo(TabletopGameVariant.BLOKUS_BASE.getMinPlayers());
        assertThat(room.getMaxPlayers()).isEqualTo(TabletopGameVariant.BLOKUS_BASE.getMaxPlayers());
    }

    @Test
    void updateSettingsAllowsVariantWithHigherMinimumWhileWaitingForMorePlayers() {
        TabletopGameRoom room = waitingTabletopRoom(TabletopGameCode.CATAN, TabletopGameVariant.CATAN_BASE);
        setRoomIdUnchecked(room, 10L);
        Member host = memberEntity(100L);
        List<TabletopGameRoomMember> members = List.of(
                member(1, 100L, false),
                member(2, 200L, false),
                member(3, 300L, false)
        );
        when(memberService.loginMemberFindByToken()).thenReturn(host);
        when(roomRepository.findById(10L)).thenReturn(Optional.of(room));
        when(roomMemberRepository.findByRoomTabletopGameRoomIdOrderBySeatNoAsc(10L)).thenReturn(members);

        TabletopGameRoomDto.RoomSummary result = service.updateSettings(
                "catan",
                10L,
                new TabletopGameRoomDto.UpdateSettingsRequest("FIVE_SIX", 45)
        );

        assertThat(room.getVariantCode()).isEqualTo(TabletopGameVariant.CATAN_FIVE_SIX);
        assertThat(room.getMinPlayers()).isEqualTo(5);
        assertThat(room.getMaxPlayers()).isEqualTo(6);
        assertThat(room.getTurnTimeSeconds()).isEqualTo(45);
        assertThat(result.getVariantCode()).isEqualTo("FIVE_SIX");
        assertThat(result.getMinPlayers()).isEqualTo(5);
        assertThat(result.getMaxPlayers()).isEqualTo(6);
        assertThat(result.getVariantFeatureTags()).containsExactly("5~6인", "카타니안 1/2", "확장 보드");
        verify(roomRepository).save(room);
    }

    @Test
    void startCatanBaseRoomCreatesSetupStateWhenGuestsAreReady() throws Exception {
        TabletopGameRoom room = waitingTabletopRoom(TabletopGameCode.CATAN, TabletopGameVariant.CATAN_BASE);
        setRoomId(room, 10L);
        Member host = memberEntity(100L);
        List<TabletopGameRoomMember> members = List.of(
                member(1, 100L, false),
                member(2, 200L, true),
                member(3, 300L, true)
        );
        when(memberService.loginMemberFindByToken()).thenReturn(host);
        when(roomRepository.findById(10L)).thenReturn(Optional.of(room));
        when(roomMemberRepository.findByRoomTabletopGameRoomIdOrderBySeatNoAsc(10L)).thenReturn(members);

        service.startGame("catan", 10L);

        assertThat(room.getRoomStatus()).isEqualTo(TabletopGameRoom.RoomStatus.PLAYING);
        CatanRules.State state = new ObjectMapper().readValue(room.getGameStateJson(), CatanRules.State.class);
        assertThat(state.variantCode).isEqualTo("BASE");
        assertThat(state.playerCount).isEqualTo(3);
        assertThat(state.phase).isEqualTo("SETUP");
        assertThat(state.players).extracting(player -> player.seatNo).containsExactly(1, 2, 3);
        verify(roomRepository).save(room);
    }

    @Test
    void startCatanBaseRoomWithOnlyHostFillsMinimumSeatsWithBots() throws Exception {
        TabletopGameRoom room = waitingTabletopRoom(TabletopGameCode.CATAN, TabletopGameVariant.CATAN_BASE);
        setRoomId(room, 10L);
        Member host = memberEntity(100L);
        List<TabletopGameRoomMember> members = List.of(member(1, 100L, false));
        when(memberService.loginMemberFindByToken()).thenReturn(host);
        when(roomRepository.findById(10L)).thenReturn(Optional.of(room));
        when(roomMemberRepository.findByRoomTabletopGameRoomIdOrderBySeatNoAsc(10L)).thenReturn(members);

        service.startGame("catan", 10L);

        CatanRules.State state = new ObjectMapper().readValue(room.getGameStateJson(), CatanRules.State.class);
        assertThat(room.getRoomStatus()).isEqualTo(TabletopGameRoom.RoomStatus.PLAYING);
        assertThat(room.getMinPlayers()).isEqualTo(3);
        assertThat(state.playerCount).isEqualTo(3);
        assertThat(state.botSeatNos).containsExactly(2, 3);
        assertThat(state.phase).isEqualTo("SETUP");
        assertThat(state.activeSeatNo).isEqualTo(1);
        verify(roomRepository).save(room);
    }

    @Test
    void startCatanBaseRoomWithReadyGuestAndRequestedBotsCreatesMixedAiState() throws Exception {
        TabletopGameRoom room = waitingTabletopRoom(TabletopGameCode.CATAN, TabletopGameVariant.CATAN_BASE);
        setRoomId(room, 10L);
        Member host = memberEntity(100L);
        List<TabletopGameRoomMember> members = List.of(
                member(1, 100L, false),
                member(2, 200L, true)
        );
        when(memberService.loginMemberFindByToken()).thenReturn(host);
        when(roomRepository.findById(10L)).thenReturn(Optional.of(room));
        when(roomMemberRepository.findByRoomTabletopGameRoomIdOrderBySeatNoAsc(10L)).thenReturn(members);

        service.startGame("catan", 10L, new TabletopGameRoomDto.StartRequest(2));

        CatanRules.State state = new ObjectMapper().readValue(room.getGameStateJson(), CatanRules.State.class);
        assertThat(room.getRoomStatus()).isEqualTo(TabletopGameRoom.RoomStatus.PLAYING);
        assertThat(state.playerCount).isEqualTo(4);
        assertThat(state.players).extracting(player -> player.seatNo).containsExactly(1, 2, 3, 4);
        assertThat(state.botSeatNos).containsExactly(3, 4);
        verify(roomRepository).save(room);
    }

    @Test
    void startCatanBaseRoomRejectsRequestedBotsWhenTotalWouldExceedMaxPlayers() {
        TabletopGameRoom room = waitingTabletopRoom(TabletopGameCode.CATAN, TabletopGameVariant.CATAN_BASE);
        setRoomIdUnchecked(room, 10L);
        Member host = memberEntity(100L);
        List<TabletopGameRoomMember> members = List.of(
                member(1, 100L, false),
                member(2, 200L, true)
        );
        when(memberService.loginMemberFindByToken()).thenReturn(host);
        when(roomRepository.findById(10L)).thenReturn(Optional.of(room));
        when(roomMemberRepository.findByRoomTabletopGameRoomIdOrderBySeatNoAsc(10L)).thenReturn(members);

        assertThatThrownBy(() -> service.startGame("catan", 10L, new TabletopGameRoomDto.StartRequest(3)))
                .isInstanceOf(BusinessLogicException.class)
                .extracting("exceptionCode")
                .isEqualTo(ExceptionCode.INVALID_INPUT_VALUE);

        assertThat(room.getRoomStatus()).isEqualTo(TabletopGameRoom.RoomStatus.WAITING);
        assertThat(room.getGameStateJson()).isNull();
    }

    @Test
    void startCatanBaseRoomRejectsRequestedBotsWhenTotalWouldStayBelowMinimumPlayers() {
        TabletopGameRoom room = waitingTabletopRoom(TabletopGameCode.CATAN, TabletopGameVariant.CATAN_BASE);
        setRoomIdUnchecked(room, 10L);
        Member host = memberEntity(100L);
        List<TabletopGameRoomMember> members = List.of(member(1, 100L, false));
        when(memberService.loginMemberFindByToken()).thenReturn(host);
        when(roomRepository.findById(10L)).thenReturn(Optional.of(room));
        when(roomMemberRepository.findByRoomTabletopGameRoomIdOrderBySeatNoAsc(10L)).thenReturn(members);

        assertThatThrownBy(() -> service.startGame("catan", 10L, new TabletopGameRoomDto.StartRequest(1)))
                .isInstanceOf(BusinessLogicException.class)
                .extracting("exceptionCode")
                .isEqualTo(ExceptionCode.INVALID_INPUT_VALUE);

        assertThat(room.getRoomStatus()).isEqualTo(TabletopGameRoom.RoomStatus.WAITING);
        assertThat(room.getGameStateJson()).isNull();
    }

    @Test
    void startCatanExpansionRoomCreatesStateForTheSelectedVariant() throws Exception {
        TabletopGameRoom room = waitingTabletopRoom(TabletopGameCode.CATAN, TabletopGameVariant.CATAN_SEAFARERS);
        setRoomId(room, 10L);
        Member host = memberEntity(100L);
        List<TabletopGameRoomMember> members = List.of(
                member(1, 100L, false),
                member(2, 200L, true),
                member(3, 300L, true)
        );
        when(memberService.loginMemberFindByToken()).thenReturn(host);
        when(roomRepository.findById(10L)).thenReturn(Optional.of(room));
        when(roomMemberRepository.findByRoomTabletopGameRoomIdOrderBySeatNoAsc(10L)).thenReturn(members);

        service.startGame("catan", 10L);

        CatanRules.State state = new ObjectMapper().readValue(room.getGameStateJson(), CatanRules.State.class);
        assertThat(state.variantCode).isEqualTo("SEAFARERS");
        assertThat(state.variantName).isEqualTo("항해사: 새 해안");
        assertThat(state.playerCount).isEqualTo(3);
        assertThat(state.phase).isEqualTo("SETUP");
        assertThat(state.seafarersRule).isTrue();
        assertThat(state.winningPoints).isEqualTo(14);
        verify(roomRepository).save(room);
    }

    @Test
    void startCatanFiveSixRoomCreatesPairedTurnStateWhenFivePlayersAreReady() throws Exception {
        TabletopGameRoom room = waitingTabletopRoom(TabletopGameCode.CATAN, TabletopGameVariant.CATAN_FIVE_SIX);
        setRoomId(room, 10L);
        Member host = memberEntity(100L);
        List<TabletopGameRoomMember> members = List.of(
                member(1, 100L, false),
                member(2, 200L, true),
                member(3, 300L, true),
                member(4, 400L, true),
                member(5, 500L, true)
        );
        when(memberService.loginMemberFindByToken()).thenReturn(host);
        when(roomRepository.findById(10L)).thenReturn(Optional.of(room));
        when(roomMemberRepository.findByRoomTabletopGameRoomIdOrderBySeatNoAsc(10L)).thenReturn(members);

        service.startGame("catan", 10L);

        CatanRules.State state = new ObjectMapper().readValue(room.getGameStateJson(), CatanRules.State.class);
        assertThat(room.getRoomStatus()).isEqualTo(TabletopGameRoom.RoomStatus.PLAYING);
        assertThat(state.variantCode).isEqualTo("FIVE_SIX");
        assertThat(state.playerCount).isEqualTo(5);
        assertThat(state.pairedTurnRule).isTrue();
        assertThat(state.catanianOneSeatNo).isEqualTo(1);
        assertThat(state.catanianTwoSeatNo).isEqualTo(4);
        assertThat(state.players).extracting(player -> player.seatNo).containsExactly(1, 2, 3, 4, 5);
        verify(roomRepository).save(room);
    }

    @Test
    void startCatanFiveSixRoomCreatesPairedTurnStateWhenSixPlayersAreReady() throws Exception {
        TabletopGameRoom room = waitingTabletopRoom(TabletopGameCode.CATAN, TabletopGameVariant.CATAN_FIVE_SIX);
        setRoomId(room, 10L);
        Member host = memberEntity(100L);
        List<TabletopGameRoomMember> members = List.of(
                member(1, 100L, false),
                member(2, 200L, true),
                member(3, 300L, true),
                member(4, 400L, true),
                member(5, 500L, true),
                member(6, 600L, true)
        );
        when(memberService.loginMemberFindByToken()).thenReturn(host);
        when(roomRepository.findById(10L)).thenReturn(Optional.of(room));
        when(roomMemberRepository.findByRoomTabletopGameRoomIdOrderBySeatNoAsc(10L)).thenReturn(members);

        service.startGame("catan", 10L);

        CatanRules.State state = new ObjectMapper().readValue(room.getGameStateJson(), CatanRules.State.class);
        assertThat(room.getRoomStatus()).isEqualTo(TabletopGameRoom.RoomStatus.PLAYING);
        assertThat(state.variantCode).isEqualTo("FIVE_SIX");
        assertThat(state.playerCount).isEqualTo(6);
        assertThat(state.pairedTurnRule).isTrue();
        assertThat(state.catanianOneSeatNo).isEqualTo(1);
        assertThat(state.catanianTwoSeatNo).isEqualTo(4);
        assertThat(state.players).extracting(player -> player.seatNo).containsExactly(1, 2, 3, 4, 5, 6);
        verify(roomRepository).save(room);
    }

    @Test
    void startCatanFiveSixRoomRejectsFourPlayersEvenWhenGuestsAreReady() {
        TabletopGameRoom room = waitingTabletopRoom(TabletopGameCode.CATAN, TabletopGameVariant.CATAN_FIVE_SIX);
        setRoomIdUnchecked(room, 10L);
        Member host = memberEntity(100L);
        List<TabletopGameRoomMember> members = List.of(
                member(1, 100L, false),
                member(2, 200L, true),
                member(3, 300L, true),
                member(4, 400L, true)
        );
        when(memberService.loginMemberFindByToken()).thenReturn(host);
        when(roomRepository.findById(10L)).thenReturn(Optional.of(room));
        when(roomMemberRepository.findByRoomTabletopGameRoomIdOrderBySeatNoAsc(10L)).thenReturn(members);

        assertThatThrownBy(() -> service.startGame("catan", 10L))
                .isInstanceOf(BusinessLogicException.class)
                .extracting("exceptionCode")
                .isEqualTo(ExceptionCode.INVALID_INPUT_VALUE);

        assertThat(room.getRoomStatus()).isEqualTo(TabletopGameRoom.RoomStatus.WAITING);
        assertThat(room.getGameStateJson()).isNull();
    }

    @Test
    void startCatanBaseRoomRejectsUnreadyGuest() {
        TabletopGameRoom room = waitingTabletopRoom(TabletopGameCode.CATAN, TabletopGameVariant.CATAN_BASE);
        setRoomIdUnchecked(room, 10L);
        Member host = memberEntity(100L);
        List<TabletopGameRoomMember> members = List.of(
                member(1, 100L, false),
                member(2, 200L, true),
                member(3, 300L, false)
        );
        when(memberService.loginMemberFindByToken()).thenReturn(host);
        when(roomRepository.findById(10L)).thenReturn(Optional.of(room));
        when(roomMemberRepository.findByRoomTabletopGameRoomIdOrderBySeatNoAsc(10L)).thenReturn(members);

        assertThatThrownBy(() -> service.startGame("catan", 10L))
                .isInstanceOf(BusinessLogicException.class)
                .extracting("exceptionCode")
                .isEqualTo(ExceptionCode.INVALID_INPUT_VALUE);

        assertThat(room.getRoomStatus()).isEqualTo(TabletopGameRoom.RoomStatus.WAITING);
        assertThat(room.getGameStateJson()).isNull();
    }

    @Test
    void startMaheBaseRoomCreatesVariantStateWhenGuestsAreReady() throws Exception {
        TabletopGameRoom room = waitingTabletopRoom(TabletopGameCode.MAHE, TabletopGameVariant.MAHE_BASE);
        setRoomId(room, 10L);
        Member host = memberEntity(100L);
        List<TabletopGameRoomMember> members = List.of(
                member(1, 100L, false),
                member(2, 200L, true)
        );
        when(memberService.loginMemberFindByToken()).thenReturn(host);
        when(roomRepository.findById(10L)).thenReturn(Optional.of(room));
        when(roomMemberRepository.findByRoomTabletopGameRoomIdOrderBySeatNoAsc(10L)).thenReturn(members);

        service.startGame("mahe", 10L);

        assertThat(room.getRoomStatus()).isEqualTo(TabletopGameRoom.RoomStatus.PLAYING);
        MaheRules.State state = new ObjectMapper().readValue(room.getGameStateJson(), MaheRules.State.class);
        assertThat(state.variantCode).isEqualTo("BASE");
        assertThat(state.variantName).isEqualTo("본게임");
        assertThat(state.playerCount).isEqualTo(2);
        assertThat(state.phase).isEqualTo("ROLLING");
        assertThat(state.activeSeatNo).isEqualTo(1);
        verify(roomRepository).save(room);
    }

    @Test
    void startBlokusDuoRoomCreatesDuoStateWhenGuestIsReady() throws Exception {
        TabletopGameRoom room = waitingTabletopRoom(TabletopGameCode.BLOKUS, TabletopGameVariant.BLOKUS_DUO);
        setRoomId(room, 10L);
        Member host = memberEntity(100L);
        List<TabletopGameRoomMember> members = List.of(
                member(1, 100L, false),
                member(2, 200L, true)
        );
        when(memberService.loginMemberFindByToken()).thenReturn(host);
        when(roomRepository.findById(10L)).thenReturn(Optional.of(room));
        when(roomMemberRepository.findByRoomTabletopGameRoomIdOrderBySeatNoAsc(10L)).thenReturn(members);

        service.startGame("blokus", 10L);

        assertThat(room.getRoomStatus()).isEqualTo(TabletopGameRoom.RoomStatus.PLAYING);
        BlokusRules.State state = new ObjectMapper().readValue(room.getGameStateJson(), BlokusRules.State.class);
        assertThat(state.variantCode).isEqualTo("DUO");
        assertThat(state.playerCount).isEqualTo(2);
        assertThat(state.duoRule).isTrue();
        assertThat(state.boardSize).isEqualTo(14);
        assertThat(state.colorOrder).containsExactly("BLUE", "YELLOW");
        assertThat(state.startPoints).extracting(point -> point.x + ":" + point.y).containsExactly("4:4", "9:9");
        verify(roomRepository).save(room);
    }

    @Test
    void startDalmutiFirstDealRevolutionRoomCreatesOptionalRuleStateWhenGuestsAreReady() throws Exception {
        TabletopGameRoom room = waitingTabletopRoom(TabletopGameCode.DALMUTI, TabletopGameVariant.DALMUTI_FIRST_DEAL_REVOLUTION);
        setRoomId(room, 10L);
        Member host = memberEntity(100L);
        List<TabletopGameRoomMember> members = List.of(
                member(1, 100L, false),
                member(2, 200L, true),
                member(3, 300L, true),
                member(4, 400L, true)
        );
        when(memberService.loginMemberFindByToken()).thenReturn(host);
        when(roomRepository.findById(10L)).thenReturn(Optional.of(room));
        when(roomMemberRepository.findByRoomTabletopGameRoomIdOrderBySeatNoAsc(10L)).thenReturn(members);

        service.startGame("dalmuti", 10L);

        assertThat(room.getRoomStatus()).isEqualTo(TabletopGameRoom.RoomStatus.PLAYING);
        DalmutiRules.State state = new ObjectMapper().readValue(room.getGameStateJson(), DalmutiRules.State.class);
        assertThat(state.variantCode).isEqualTo("FIRST_DEAL_REVOLUTION");
        assertThat(state.playerCount).isEqualTo(4);
        assertThat(state.roundNo).isEqualTo(1);
        assertThat(state.firstDealRevolutionRule).isTrue();
        assertThat(state.revolutionDeclared).isTrue();
        assertThat(state.taxExchanges).isEmpty();
        assertThat(state.turnOrderSeatNos).containsExactly(1, 2, 3, 4);
        verify(roomRepository).save(room);
    }

    @Test
    void startDalmutiStrippedDeckRoomCreatesRemovedRankStateWhenGuestsAreReady() throws Exception {
        TabletopGameRoom room = waitingTabletopRoom(TabletopGameCode.DALMUTI, TabletopGameVariant.DALMUTI_STRIPPED_DECK);
        setRoomId(room, 10L);
        Member host = memberEntity(100L);
        List<TabletopGameRoomMember> members = List.of(
                member(1, 100L, false),
                member(2, 200L, true),
                member(3, 300L, true),
                member(4, 400L, true),
                member(5, 500L, true)
        );
        when(memberService.loginMemberFindByToken()).thenReturn(host);
        when(roomRepository.findById(10L)).thenReturn(Optional.of(room));
        when(roomMemberRepository.findByRoomTabletopGameRoomIdOrderBySeatNoAsc(10L)).thenReturn(members);

        service.startGame("dalmuti", 10L);

        assertThat(room.getRoomStatus()).isEqualTo(TabletopGameRoom.RoomStatus.PLAYING);
        DalmutiRules.State state = new ObjectMapper().readValue(room.getGameStateJson(), DalmutiRules.State.class);
        assertThat(state.variantCode).isEqualTo("STRIPPED_DECK");
        assertThat(state.playerCount).isEqualTo(5);
        assertThat(state.strippedDeckRule).isTrue();
        assertThat(state.removedRanks).containsExactly(12);
        assertThat(state.players).extracting(player -> player.seatNo).containsExactly(1, 2, 3, 4, 5);
        verify(roomRepository).save(room);
    }

    @Test
    void startSixNimmtBaseRoomCreatesOfficialBaseStateWhenGuestsAreReady() throws Exception {
        TabletopGameRoom room = waitingTabletopRoom(TabletopGameCode.SIX_NIMMT, TabletopGameVariant.SIX_NIMMT_BASE);
        setRoomId(room, 10L);
        Member host = memberEntity(100L);
        List<TabletopGameRoomMember> members = List.of(
                member(1, 100L, false),
                member(2, 200L, true)
        );
        when(memberService.loginMemberFindByToken()).thenReturn(host);
        when(roomRepository.findById(10L)).thenReturn(Optional.of(room));
        when(roomMemberRepository.findByRoomTabletopGameRoomIdOrderBySeatNoAsc(10L)).thenReturn(members);

        service.startGame("six-nimmt", 10L);

        assertThat(room.getRoomStatus()).isEqualTo(TabletopGameRoom.RoomStatus.PLAYING);
        SixNimmtRules.State state = new ObjectMapper().readValue(room.getGameStateJson(), SixNimmtRules.State.class);
        assertThat(state.variantCode).isEqualTo("BASE");
        assertThat(state.playerCount).isEqualTo(2);
        assertThat(state.phase).isEqualTo("SELECTING");
        assertThat(state.players).hasSize(2).allSatisfy(player -> assertThat(player.hand).hasSize(10));
        assertThat(state.rows).hasSize(4).allSatisfy(row -> assertThat(row.cards).hasSize(1));
        assertThat(state.deck).hasSize(80);
        List<Integer> values = new ArrayList<>();
        state.deck.forEach(card -> values.add(card.value));
        state.rows.forEach(row -> row.cards.forEach(card -> values.add(card.value)));
        state.players.forEach(player -> player.hand.forEach(card -> values.add(card.value)));
        assertThat(values).hasSize(104).doesNotHaveDuplicates();
        assertThat(values).contains(1, 55, 104);
        verify(roomRepository).save(room);
    }

    @Test
    void startPokerBaseRoomWithRequestedBotCreatesRequestedAiOpponentCount() throws Exception {
        TabletopGameRoom room = waitingTabletopRoom(TabletopGameCode.POKER, TabletopGameVariant.POKER_BASE);
        setRoomId(room, 10L);
        Member host = memberEntity(100L);
        List<TabletopGameRoomMember> members = List.of(member(1, 100L, false));
        when(memberService.loginMemberFindByToken()).thenReturn(host);
        when(roomRepository.findById(10L)).thenReturn(Optional.of(room));
        when(roomMemberRepository.findByRoomTabletopGameRoomIdOrderBySeatNoAsc(10L)).thenReturn(members);

        service.startGame("poker", 10L, new TabletopGameRoomDto.StartRequest(1));

        assertThat(room.getRoomStatus()).isEqualTo(TabletopGameRoom.RoomStatus.PLAYING);
        PokerRules.State state = new ObjectMapper().readValue(room.getGameStateJson(), PokerRules.State.class);
        assertThat(state.playerCount).isEqualTo(2);
        assertThat(state.humanCount).isEqualTo(1);
        assertThat(state.players).filteredOn(player -> player.bot).hasSize(1);
        verify(roomRepository).save(room);
    }

    @Test
    void sixNimmtSnapshotShowsOnlyViewerHandAfterGameStart() throws Exception {
        TabletopGameRoom room = tabletopRoom(TabletopGameCode.SIX_NIMMT, TabletopGameVariant.SIX_NIMMT_BASE);
        setRoomId(room, 10L);
        Member viewer = memberEntity(200L);
        List<TabletopGameRoomMember> members = List.of(
                member(1, 100L),
                member(2, 200L)
        );
        room.updateGameStateJson(new ObjectMapper().writeValueAsString(new SixNimmtRules().newGame(TabletopGameVariant.SIX_NIMMT_BASE, 2)));
        when(memberService.loginMemberFindByToken()).thenReturn(viewer);
        when(roomRepository.findById(10L)).thenReturn(Optional.of(room));
        when(roomMemberRepository.findByRoomTabletopGameRoomIdAndMemberMemberId(10L, 200L))
                .thenReturn(Optional.of(members.get(1)));
        when(roomMemberRepository.findByRoomTabletopGameRoomIdOrderBySeatNoAsc(10L)).thenReturn(members);

        TabletopGameRoomDto.StatePayload result = service.getState("six-nimmt", 10L);

        assertThat(result.getEventId()).isNotBlank();
        assertThat(result.getServerSentAt()).isNotBlank();
        SixNimmtRules.State visible = (SixNimmtRules.State) result.getGameState();
        SixNimmtRules.PlayerState first = sixNimmtPlayer(visible, 1);
        SixNimmtRules.PlayerState second = sixNimmtPlayer(visible, 2);
        assertThat(first.hand).isEmpty();
        assertThat(first.handCount).isEqualTo(10);
        assertThat(second.hand).hasSize(10);
        assertThat(second.handCount).isEqualTo(10);
    }

    @Test
    void sixNimmtActionBroadcastsPlacementStepsBeforeFinalState() throws Exception {
        TabletopGameRoom room = tabletopRoom(TabletopGameCode.SIX_NIMMT, TabletopGameVariant.SIX_NIMMT_BASE);
        setRoomId(room, 10L);
        Member me = memberEntity(200L);
        List<TabletopGameRoomMember> members = List.of(
                member(1, 100L),
                member(2, 200L)
        );
        room.updateGameStateJson(new ObjectMapper().writeValueAsString(sixNimmtStateWaitingForSecondSelection()));
        when(memberService.loginMemberFindByToken()).thenReturn(me);
        when(roomRepository.findById(10L)).thenReturn(Optional.of(room));
        when(roomMemberRepository.findByRoomTabletopGameRoomIdAndMemberMemberId(10L, 200L))
                .thenReturn(Optional.of(members.get(1)));
        when(roomMemberRepository.findByRoomTabletopGameRoomIdOrderBySeatNoAsc(10L)).thenReturn(members);

        TabletopGameRoomDto.StatePayload result = service.handleAction("six-nimmt", 10L, sixNimmtSelect("C90"));

        ArgumentCaptor<TabletopGameRoomDto.StatePayload> payloadCaptor = ArgumentCaptor.forClass(TabletopGameRoomDto.StatePayload.class);
        verify(realtimeFanoutPublisher, times(3)).convertAndSend(eq("/sub/game/six-nimmt/room/10"), payloadCaptor.capture());
        List<TabletopGameRoomDto.StatePayload> payloads = payloadCaptor.getAllValues();
        assertThat(payloads).extracting(TabletopGameRoomDto.StatePayload::getEventType)
                .containsExactly("six_nimmt_resolution_step", "six_nimmt_resolution_step", "game_action");
        SixNimmtRules.State firstStep = (SixNimmtRules.State) payloads.get(0).getGameState();
        SixNimmtRules.State secondStep = (SixNimmtRules.State) payloads.get(1).getGameState();
        SixNimmtRules.State finalState = (SixNimmtRules.State) payloads.get(2).getGameState();
        assertThat(firstStep.phase).isEqualTo("RESOLVING");
        assertThat(firstStep.rows.get(1).cards).extracting(card -> card.value).containsExactly(20, 25);
        assertThat(secondStep.rows.get(3).cards).extracting(card -> card.value).containsExactly(80, 90);
        assertThat(finalState.phase).isEqualTo("SELECTING");
        assertThat(finalState.turnNo).isEqualTo(2);
        SixNimmtRules.State viewerState = (SixNimmtRules.State) result.getGameState();
        assertThat(sixNimmtPlayer(viewerState, 2).hand).extracting(card -> card.value).containsExactly(91);
    }

    @Test
    void sixNimmtActionBroadcastsOnlyAfterTransactionCommit() throws Exception {
        TabletopGameRoom room = tabletopRoom(TabletopGameCode.SIX_NIMMT, TabletopGameVariant.SIX_NIMMT_BASE);
        setRoomId(room, 10L);
        Member me = memberEntity(200L);
        List<TabletopGameRoomMember> members = List.of(
                member(1, 100L),
                member(2, 200L)
        );
        room.updateGameStateJson(new ObjectMapper().writeValueAsString(sixNimmtStateWaitingForSecondSelection()));
        when(memberService.loginMemberFindByToken()).thenReturn(me);
        when(roomRepository.findById(10L)).thenReturn(Optional.of(room));
        when(roomMemberRepository.findByRoomTabletopGameRoomIdAndMemberMemberId(10L, 200L))
                .thenReturn(Optional.of(members.get(1)));
        when(roomMemberRepository.findByRoomTabletopGameRoomIdOrderBySeatNoAsc(10L)).thenReturn(members);

        TransactionSynchronizationManager.initSynchronization();
        try {
            service.handleAction("six-nimmt", 10L, sixNimmtSelect("C90"));

            verifyNoInteractions(realtimeFanoutPublisher);
            List<TransactionSynchronization> synchronizations = TransactionSynchronizationManager.getSynchronizations();
            assertThat(synchronizations).hasSize(3);

            synchronizations.forEach(TransactionSynchronization::afterCommit);

            ArgumentCaptor<TabletopGameRoomDto.StatePayload> payloadCaptor = ArgumentCaptor.forClass(TabletopGameRoomDto.StatePayload.class);
            verify(realtimeFanoutPublisher, times(3)).convertAndSend(eq("/sub/game/six-nimmt/room/10"), payloadCaptor.capture());
            assertThat(payloadCaptor.getAllValues()).extracting(TabletopGameRoomDto.StatePayload::getEventType)
                    .containsExactly("six_nimmt_resolution_step", "six_nimmt_resolution_step", "game_action");
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void catanWinningActionMarksTheRoomFinishedAndClearsReadyStates() throws Exception {
        TabletopGameRoom room = tabletopRoom(TabletopGameCode.CATAN, TabletopGameVariant.CATAN_BASE);
        setRoomId(room, 10L);
        Member me = memberEntity(100L);
        List<TabletopGameRoomMember> members = List.of(member(1, 100L), member(2, 200L), member(3, 300L));
        room.updateGameStateJson(new ObjectMapper().writeValueAsString(catanStateOnePointAwayFromVictory()));
        when(memberService.loginMemberFindByToken()).thenReturn(me);
        when(roomRepository.findById(10L)).thenReturn(Optional.of(room));
        when(roomMemberRepository.findByRoomTabletopGameRoomIdAndMemberMemberId(10L, 100L))
                .thenReturn(Optional.of(members.get(0)));
        when(roomMemberRepository.findByRoomTabletopGameRoomIdOrderBySeatNoAsc(10L)).thenReturn(members);

        TabletopGameRoomDto.StatePayload result = service.handleAction(
                "catan",
                10L,
                new TabletopGameRoomDto.ActionRequest("BUY_DEVELOPMENT_CARD", null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null)
        );

        assertThat(room.getRoomStatus()).isEqualTo(TabletopGameRoom.RoomStatus.FINISHED);
        assertThat(result.getRoom().getRoomStatus()).isEqualTo("FINISHED");
        CatanRules.State visibleState = (CatanRules.State) result.getGameState();
        assertThat(visibleState.phase).isEqualTo("FINISHED");
        assertThat(visibleState.winnerSeatNo).isEqualTo(1);
        assertThat(catanPlayer(visibleState, 1).victoryPoints).isEqualTo(10);
        verify(roomMemberRepository).saveAll(members);
        verify(roomRepository).save(room);
    }

    @Test
    void sanitizeCatanStateHidesDevelopmentVictoryPointsFromOtherPlayers() throws Exception {
        TabletopGameRoom room = mock(TabletopGameRoom.class);
        when(room.getTabletopGameRoomId()).thenReturn(10L);
        when(roomMemberRepository.findByRoomTabletopGameRoomIdAndMemberMemberId(10L, 200L))
                .thenReturn(Optional.of(member(2, 200L)));
        CatanRules.State source = catanStateWithHiddenVictoryPoint();

        CatanRules.State visible = sanitizeCatanState(room, source, 200L);

        CatanRules.PlayerState first = catanPlayer(visible, 1);
        assertThat(first.publicVictoryPoints).isEqualTo(2);
        assertThat(first.victoryPoints).isEqualTo(2);
        assertThat(first.developmentVictoryPoints).isZero();
        assertThat(first.developmentCards).isEmpty();
    }

    @Test
    void sanitizeCatanStateShowsOwnDevelopmentVictoryPointsToTheViewer() throws Exception {
        TabletopGameRoom room = mock(TabletopGameRoom.class);
        when(room.getTabletopGameRoomId()).thenReturn(10L);
        when(roomMemberRepository.findByRoomTabletopGameRoomIdAndMemberMemberId(10L, 100L))
                .thenReturn(Optional.of(member(1, 100L)));
        CatanRules.State source = catanStateWithHiddenVictoryPoint();

        CatanRules.State visible = sanitizeCatanState(room, source, 100L);

        CatanRules.PlayerState first = catanPlayer(visible, 1);
        assertThat(first.publicVictoryPoints).isEqualTo(2);
        assertThat(first.victoryPoints).isEqualTo(3);
        assertThat(first.developmentVictoryPoints).isEqualTo(1);
        assertThat(first.developmentCards).extracting(card -> card.type).containsExactly("VICTORY_POINT");
    }

    @Test
    void sanitizeCatanStateIncludesPublicResourceBankCounts() throws Exception {
        TabletopGameRoom room = mock(TabletopGameRoom.class);
        when(room.getTabletopGameRoomId()).thenReturn(10L);
        when(roomMemberRepository.findByRoomTabletopGameRoomIdAndMemberMemberId(10L, 100L))
                .thenReturn(Optional.of(member(1, 100L)));
        CatanRules.State source = catanStateWithHiddenVictoryPoint();
        catanPlayer(source, 1).resources.put("ORE", 3);
        catanPlayer(source, 2).resources.put("ORE", 4);
        catanPlayer(source, 2).resources.put("BRICK", 2);

        CatanRules.State visible = sanitizeCatanState(room, source, 100L);

        assertThat(visible.resourceBank).containsAllEntriesOf(Map.of(
                "ORE", 12,
                "BRICK", 17,
                "LUMBER", 19,
                "WOOL", 19,
                "GRAIN", 19
        ));
    }

    @Test
    void sanitizeCatanStateHidesStolenResourceFromUninvolvedPlayers() throws Exception {
        TabletopGameRoom room = mock(TabletopGameRoom.class);
        when(room.getTabletopGameRoomId()).thenReturn(10L);
        when(roomMemberRepository.findByRoomTabletopGameRoomIdAndMemberMemberId(10L, 300L))
                .thenReturn(Optional.of(member(3, 300L)));
        CatanRules.State source = catanStateWithRobberStealEvent();

        CatanRules.State visible = sanitizeCatanState(room, source, 300L);

        assertThat(visible.events.get(0).eventType).isEqualTo("MOVE_ROBBER");
        assertThat(visible.events.get(0).seatNo).isEqualTo(1);
        assertThat(visible.events.get(0).targetSeatNo).isEqualTo(2);
        assertThat(visible.events.get(0).resourceType).isNull();
    }

    @Test
    void sanitizeCatanStateShowsStolenResourceToActorAndTarget() throws Exception {
        TabletopGameRoom room = mock(TabletopGameRoom.class);
        when(room.getTabletopGameRoomId()).thenReturn(10L);
        when(roomMemberRepository.findByRoomTabletopGameRoomIdAndMemberMemberId(10L, 100L))
                .thenReturn(Optional.of(member(1, 100L)));
        when(roomMemberRepository.findByRoomTabletopGameRoomIdAndMemberMemberId(10L, 200L))
                .thenReturn(Optional.of(member(2, 200L)));
        CatanRules.State source = catanStateWithRobberStealEvent();

        CatanRules.State actorVisible = sanitizeCatanState(room, source, 100L);
        CatanRules.State targetVisible = sanitizeCatanState(room, source, 200L);

        assertThat(actorVisible.events.get(0).resourceType).isEqualTo("ORE");
        assertThat(targetVisible.events.get(0).resourceType).isEqualTo("ORE");
    }

    @Test
    void sanitizeDalmutiStateHidesTaxReturnCardIdsFromOtherPlayers() throws Exception {
        TabletopGameRoom room = mock(TabletopGameRoom.class);
        when(room.getTabletopGameRoomId()).thenReturn(10L);
        when(roomMemberRepository.findByRoomTabletopGameRoomIdAndMemberMemberId(10L, 200L))
                .thenReturn(Optional.of(member(2, 200L)));
        DalmutiRules.State source = dalmutiStateWithTaxReturnEvent();

        DalmutiRules.State visible = sanitizeDalmutiState(room, source, 200L);

        assertThat(visible.events.get(0).eventType).isEqualTo("RETURN_TAX");
        assertThat(visible.events.get(0).cardIds).isEmpty();
        assertThat(visible.taxExchanges.get(0).dalmutiReturnCardIds).isEmpty();
        assertThat(visible.players.stream().filter(player -> player.seatNo == 1).findFirst().orElseThrow().hand).isEmpty();
    }

    @Test
    void sanitizeDalmutiStateShowsTaxReturnCardIdsToTheActor() throws Exception {
        TabletopGameRoom room = mock(TabletopGameRoom.class);
        when(room.getTabletopGameRoomId()).thenReturn(10L);
        when(roomMemberRepository.findByRoomTabletopGameRoomIdAndMemberMemberId(10L, 100L))
                .thenReturn(Optional.of(member(1, 100L)));
        DalmutiRules.State source = dalmutiStateWithTaxReturnEvent();

        DalmutiRules.State visible = sanitizeDalmutiState(room, source, 100L);

        assertThat(visible.events.get(0).cardIds).containsExactly("D2");
        assertThat(visible.taxExchanges.get(0).dalmutiReturnCardIds).containsExactly("D2");
        assertThat(visible.players.stream().filter(player -> player.seatNo == 1).findFirst().orElseThrow().hand)
                .extracting(card -> card.id)
                .containsExactly("D1", "D2");
    }

    private DalmutiRules.State dalmutiStateWithTaxReturnEvent() {
        DalmutiRules.State state = new DalmutiRules.State();
        state.game = "DALMUTI";
        state.phase = "TAX_RETURN";
        state.playerCount = 4;
        state.players.add(dalmutiPlayer(1, dalmutiCard("D1", 8), dalmutiCard("D2", 12)));
        state.players.add(dalmutiPlayer(2, dalmutiCard("P1", 1), dalmutiCard("P2", 2)));
        state.players.add(dalmutiPlayer(3, dalmutiCard("M1", 10)));
        state.players.add(dalmutiPlayer(4, dalmutiCard("M2", 11)));

        DalmutiRules.TaxExchange exchange = new DalmutiRules.TaxExchange();
        exchange.dalmutiSeatNo = 1;
        exchange.peonSeatNo = 2;
        exchange.count = 1;
        exchange.dalmutiReturnCardIds = new ArrayList<>(List.of("D2"));
        state.taxExchanges.add(exchange);

        DalmutiRules.Event event = new DalmutiRules.Event();
        event.eventNo = 1;
        event.eventType = "RETURN_TAX";
        event.seatNo = 1;
        event.cardIds = new ArrayList<>(List.of("D2"));
        event.count = 1;
        state.events.add(event);
        return state;
    }

    private DalmutiRules.PlayerState dalmutiPlayer(int seatNo, DalmutiRules.Card... cards) {
        DalmutiRules.PlayerState player = new DalmutiRules.PlayerState();
        player.seatNo = seatNo;
        player.hand = new ArrayList<>(List.of(cards));
        return player;
    }

    private DalmutiRules.Card dalmutiCard(String id, int rank) {
        DalmutiRules.Card card = new DalmutiRules.Card();
        card.id = id;
        card.rank = rank;
        card.name = "계급 " + rank;
        return card;
    }

    private CatanRules.State catanStateWithHiddenVictoryPoint() {
        CatanRules.State state = new CatanRules.State();
        state.game = "CATAN";
        CatanRules.PlayerState first = catanPlayer(1, 2, 3, 1);
        CatanRules.DevelopmentCard victoryPoint = new CatanRules.DevelopmentCard();
        victoryPoint.id = "VP1";
        victoryPoint.type = "VICTORY_POINT";
        first.developmentCards.add(victoryPoint);
        state.players.add(first);
        state.players.add(catanPlayer(2, 4, 4, 0));
        return state;
    }

    private CatanRules.State catanStateWithRobberStealEvent() {
        CatanRules.State state = new CatanRules.State();
        state.game = "CATAN";
        state.players.add(catanPlayer(1, 2, 2, 0));
        state.players.add(catanPlayer(2, 2, 2, 0));
        state.players.add(catanPlayer(3, 2, 2, 0));

        CatanRules.Event event = new CatanRules.Event();
        event.eventNo = 1;
        event.eventType = "MOVE_ROBBER";
        event.seatNo = 1;
        event.hexId = 7;
        event.targetSeatNo = 2;
        event.resourceType = "ORE";
        state.events.add(event);
        return state;
    }

    private CatanRules.State catanStateOnePointAwayFromVictory() {
        CatanRules.State state = new CatanRules.State();
        state.game = "CATAN";
        state.variantCode = "BASE";
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        state.turnNo = 2;
        state.winningPoints = 10;

        CatanRules.PlayerState first = catanPlayer(1, 9, 9, 0);
        first.resources.put("GRAIN", 1);
        first.resources.put("WOOL", 1);
        first.resources.put("ORE", 1);
        first.resources.put("BRICK", 0);
        first.resources.put("LUMBER", 0);
        state.players.add(first);
        state.players.add(catanPlayer(2, 2, 2, 0));
        state.players.add(catanPlayer(3, 2, 2, 0));
        for (int id = 1; id <= 5; id++) {
            CatanRules.Vertex vertex = new CatanRules.Vertex();
            vertex.id = id;
            vertex.ownerSeatNo = 1;
            vertex.buildingType = id <= 4 ? "CITY" : "SETTLEMENT";
            state.vertices.add(vertex);
        }
        CatanRules.DevelopmentCard victoryPoint = new CatanRules.DevelopmentCard();
        victoryPoint.id = "VP1";
        victoryPoint.type = "VICTORY_POINT";
        state.developmentDeck.add(victoryPoint);
        return state;
    }

    private CatanRules.PlayerState catanPlayer(int seatNo, int publicVictoryPoints, int victoryPoints, int developmentVictoryPoints) {
        CatanRules.PlayerState player = new CatanRules.PlayerState();
        player.seatNo = seatNo;
        player.publicVictoryPoints = publicVictoryPoints;
        player.victoryPoints = victoryPoints;
        player.developmentVictoryPoints = developmentVictoryPoints;
        return player;
    }

    private CatanRules.PlayerState catanPlayer(CatanRules.State state, int seatNo) {
        return state.players.stream()
                .filter(player -> player.seatNo == seatNo)
                .findFirst()
                .orElseThrow();
    }

    private CatanRules.State sanitizeCatanState(TabletopGameRoom room, CatanRules.State source, Long viewerMemberId) throws Exception {
        Method method = TabletopGameRoomService.class.getDeclaredMethod(
                "sanitizeCatanState",
                TabletopGameRoom.class,
                CatanRules.State.class,
                Long.class
        );
        method.setAccessible(true);
        return (CatanRules.State) method.invoke(service, room, source, viewerMemberId);
    }

    private DalmutiRules.State sanitizeDalmutiState(TabletopGameRoom room, DalmutiRules.State source, Long viewerMemberId) throws Exception {
        Method method = TabletopGameRoomService.class.getDeclaredMethod(
                "sanitizeDalmutiState",
                TabletopGameRoom.class,
                DalmutiRules.State.class,
                Long.class
        );
        method.setAccessible(true);
        return (DalmutiRules.State) method.invoke(service, room, source, viewerMemberId);
    }

    private SixNimmtRules.State sixNimmtStateWaitingForSecondSelection() {
        SixNimmtRules.State state = new SixNimmtRules.State();
        state.game = "SIX_NIMMT";
        state.variantCode = "BASE";
        state.variantName = "Base";
        state.playerCount = 2;
        state.roundNo = 1;
        state.turnNo = 1;
        state.phase = "SELECTING";
        state.rows = new ArrayList<>(List.of(
                sixNimmtRow(10),
                sixNimmtRow(20),
                sixNimmtRow(30),
                sixNimmtRow(80)
        ));
        state.players.add(sixNimmtPlayerState(1, sixNimmtCards(26)));
        state.players.add(sixNimmtPlayerState(2, sixNimmtCards(90, 91)));
        SixNimmtRules.Card selected = sixNimmtCard(25);
        selected.seatNo = 1;
        state.players.get(0).selectedCard = selected;
        state.selectedSeatNos.add(1);
        return state;
    }

    private SixNimmtRules.PlayerState sixNimmtPlayer(SixNimmtRules.State state, int seatNo) {
        return state.players.stream()
                .filter(player -> player.seatNo == seatNo)
                .findFirst()
                .orElseThrow();
    }

    private SixNimmtRules.PlayerState sixNimmtPlayerState(int seatNo, ArrayList<SixNimmtRules.Card> hand) {
        SixNimmtRules.PlayerState player = new SixNimmtRules.PlayerState();
        player.seatNo = seatNo;
        player.hand = hand;
        return player;
    }

    private SixNimmtRules.Row sixNimmtRow(int... values) {
        SixNimmtRules.Row row = new SixNimmtRules.Row();
        row.cards = sixNimmtCards(values);
        return row;
    }

    private ArrayList<SixNimmtRules.Card> sixNimmtCards(int... values) {
        ArrayList<SixNimmtRules.Card> cards = new ArrayList<>();
        for (int value : values) {
            cards.add(sixNimmtCard(value));
        }
        return cards;
    }

    private SixNimmtRules.Card sixNimmtCard(int value) {
        SixNimmtRules.Card card = new SixNimmtRules.Card();
        card.id = "C" + value;
        card.value = value;
        card.bulls = new SixNimmtRules().bulls(value);
        return card;
    }

    private TabletopGameRoomDto.ActionRequest sixNimmtSelect(String cardId) {
        return new TabletopGameRoomDto.ActionRequest(
                "SELECT_CARD", null, null, null, null, null, null, List.of(cardId),
                null, null, null, null, null, null, null, null, null, null
        );
    }

    private TabletopGameRoom tabletopRoom(TabletopGameCode gameCode, TabletopGameVariant variant) {
        return tabletopRoom(gameCode, variant, TabletopGameRoom.RoomStatus.PLAYING);
    }

    private TabletopGameRoom waitingTabletopRoom(TabletopGameCode gameCode, TabletopGameVariant variant) {
        return tabletopRoom(gameCode, variant, TabletopGameRoom.RoomStatus.WAITING);
    }

    private TabletopGameRoom tabletopRoom(TabletopGameCode gameCode,
                                          TabletopGameVariant variant,
                                          TabletopGameRoom.RoomStatus roomStatus) {
        return TabletopGameRoom.builder()
                .gameCode(gameCode)
                .variantCode(variant)
                .roomCode("ROOMCODE")
                .title("테스트 방")
                .hostMemberId(100L)
                .chatRoomId(1L)
                .minPlayers(variant.getMinPlayers())
                .maxPlayers(variant.getMaxPlayers())
                .turnTimeSeconds(30)
                .roomStatus(roomStatus)
                .build();
    }

    private void setRoomId(TabletopGameRoom room, Long roomId) throws Exception {
        Field field = TabletopGameRoom.class.getDeclaredField("tabletopGameRoomId");
        field.setAccessible(true);
        field.set(room, roomId);
    }

    private void setRoomIdUnchecked(TabletopGameRoom room, Long roomId) {
        try {
            setRoomId(room, roomId);
        } catch (Exception exception) {
            throw new AssertionError(exception);
        }
    }

    private ChatRoom chatRoom(Long chatRoomId) {
        ChatRoom chatRoom = ChatRoom.builder()
                .title("게임 채팅")
                .type(ChatRoom.ChatRoomType.GROUP)
                .build();
        setChatRoomIdUnchecked(chatRoom, chatRoomId);
        return chatRoom;
    }

    private void setChatRoomIdUnchecked(ChatRoom chatRoom, Long chatRoomId) {
        try {
            Field field = ChatRoom.class.getDeclaredField("chatRoomId");
            field.setAccessible(true);
            field.set(chatRoom, chatRoomId);
        } catch (Exception exception) {
            throw new AssertionError(exception);
        }
    }

    private TabletopGameRoomMember member(int seatNo) {
        return member(seatNo, seatNo);
    }

    private TabletopGameRoomMember member(int seatNo, long memberId) {
        return member(seatNo, memberId, false);
    }

    private TabletopGameRoomMember member(int seatNo, long memberId, boolean ready) {
        return TabletopGameRoomMember.builder()
                .room(null)
                .member(memberEntity(memberId))
                .seatNo(seatNo)
                .ready(ready)
                .build();
    }

    private Member memberEntity(long memberId) {
        Member member = new Member();
        member.setMemberId(memberId);
        member.setName("플레이어 " + memberId);
        return member;
    }
}
