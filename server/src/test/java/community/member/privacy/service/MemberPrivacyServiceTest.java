package community.member.privacy.service;

import community.board.entity.Board;
import community.board.repository.BoardRepository;
import community.comment.entity.Comment;
import community.comment.repository.CommentRepository;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.member.entity.Member;
import community.member.privacy.dto.MemberPrivacyDto;
import community.member.privacy.entity.MemberConsent;
import community.member.privacy.repository.MemberConsentRepository;
import community.notification.service.MemberNotificationService;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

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

class MemberPrivacyServiceTest {

    @Test
    void updateConsentRejectsRequiredConsentWithdrawal() {
        MemberConsentRepository consentRepository = mock(MemberConsentRepository.class);
        MemberPrivacyService service = service(consentRepository, mock(BoardRepository.class), mock(CommentRepository.class), mock(MemberNotificationService.class));
        MemberPrivacyDto.ConsentUpdateRequest request = consentRequest("PRIVACY_POLICY", false);

        assertThatThrownBy(() -> service.updateConsent(member(7L), request))
                .isInstanceOfSatisfying(BusinessLogicException.class, exception ->
                        assertThat(exception.getExceptionCode()).isEqualTo(ExceptionCode.INVALID_INPUT_VALUE));

        verify(consentRepository, never()).save(any(MemberConsent.class));
    }

    @Test
    void updateConsentSavesOptionalConsentAndCreatesNotification() {
        MemberConsentRepository consentRepository = mock(MemberConsentRepository.class);
        MemberNotificationService notificationService = mock(MemberNotificationService.class);
        MemberPrivacyService service = service(consentRepository, mock(BoardRepository.class), mock(CommentRepository.class), notificationService);
        Member member = member(7L);
        when(consentRepository.findByMemberIdAndConsentType(7L, MemberConsent.ConsentType.ADS_PERSONALIZATION))
                .thenReturn(Optional.empty());
        when(consentRepository.save(any(MemberConsent.class))).thenAnswer(invocation -> invocation.getArgument(0));

        MemberPrivacyDto.ConsentUpdateResponse response = service.updateConsent(member, consentRequest("ADS_PERSONALIZATION", true));

        assertThat(response.getConsent().getConsentType()).isEqualTo("ADS_PERSONALIZATION");
        assertThat(response.getConsent().isGranted()).isTrue();
        assertThat(response.getConsent().getSource()).isEqualTo("USER_SETTING");
        verify(consentRepository).save(any(MemberConsent.class));
        verify(notificationService).createNotification(
                eq(7L),
                eq("PRIVACY"),
                eq("INFO"),
                any(String.class),
                any(String.class),
                eq("/app/mypage"),
                eq("{\"consentType\":\"ADS_PERSONALIZATION\"}")
        );
    }

    @Test
    void exportDataIncludesProfileContentAndTruncationFlag() {
        MemberConsentRepository consentRepository = mock(MemberConsentRepository.class);
        BoardRepository boardRepository = mock(BoardRepository.class);
        CommentRepository commentRepository = mock(CommentRepository.class);
        MemberPrivacyService service = service(consentRepository, boardRepository, commentRepository, mock(MemberNotificationService.class));
        Member member = member(7L);
        Board board = board(10L, member);
        Comment comment = comment(20L, member, board);
        PageRequest pageRequest = PageRequest.of(0, 1000);

        when(consentRepository.findByMemberIdOrderByConsentTypeAsc(7L)).thenReturn(List.of());
        when(boardRepository.findByMemberOrderByCreatedAtDescBoardIdDesc(eq(member), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(board), pageRequest, 1001));
        when(commentRepository.findByMemberOrderByCreatedAtDescCommentIdDesc(eq(member), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(comment), pageRequest, 1));

        MemberPrivacyDto.ExportResponse response = service.exportData(member);

        assertThat(response.getProfile().getMemberId()).isEqualTo(7L);
        assertThat(response.getProfile().getEmail()).isEqualTo("member7@example.com");
        assertThat(response.getConsents()).hasSize(MemberConsent.ConsentType.values().length);
        assertThat(response.getContent().getBoards()).extracting(MemberPrivacyDto.BoardExport::getBoardId)
                .containsExactly(10L);
        assertThat(response.getContent().getComments()).extracting(MemberPrivacyDto.CommentExport::getCommentId)
                .containsExactly(20L);
        assertThat(response.getContent().getExportLimit()).isEqualTo(1000);
        assertThat(response.getContent().isTruncated()).isTrue();
    }

    private MemberPrivacyService service(MemberConsentRepository consentRepository,
                                         BoardRepository boardRepository,
                                         CommentRepository commentRepository,
                                         MemberNotificationService notificationService) {
        return new MemberPrivacyService(consentRepository, boardRepository, commentRepository, notificationService);
    }

    private MemberPrivacyDto.ConsentUpdateRequest consentRequest(String consentType, boolean granted) {
        MemberPrivacyDto.ConsentUpdateRequest request = new MemberPrivacyDto.ConsentUpdateRequest();
        request.setConsentType(consentType);
        request.setGranted(granted);
        return request;
    }

    private Member member(long memberId) {
        Member member = new Member();
        member.setMemberId(memberId);
        member.setEmail("member" + memberId + "@example.com");
        member.setName("Member " + memberId);
        member.setPhone("010-0000-0000");
        member.setAddress("Seoul");
        member.setPoint(120);
        member.setBoardCount(2);
        member.setCommentCount(3);
        member.setMemberStatus(Member.MemberStatus.MEMBER_ACTIVE);
        member.setAuthProvider(Member.AuthProvider.LOCAL);
        return member;
    }

    private Board board(long boardId, Member member) {
        Board board = new Board();
        board.setBoardId(boardId);
        board.setMember(member);
        board.setKindOfBoard(Board.KindOfBoard.FREE_BOARD);
        board.setTitle("Export board");
        board.setContents("Export board contents");
        board.setLikeCount(4);
        board.setViewCount(5);
        return board;
    }

    private Comment comment(long commentId, Member member, Board board) {
        Comment comment = new Comment();
        comment.setCommentId(commentId);
        comment.setMember(member);
        comment.setBoard(board);
        comment.setContents("Export comment");
        comment.setLikeCount(6);
        return comment;
    }
}
