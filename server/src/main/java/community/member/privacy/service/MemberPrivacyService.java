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
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@Transactional
@RequiredArgsConstructor
public class MemberPrivacyService {
    private static final int EXPORT_ITEM_LIMIT = 1000;

    private final MemberConsentRepository memberConsentRepository;
    private final BoardRepository boardRepository;
    private final CommentRepository commentRepository;
    private final MemberNotificationService memberNotificationService;

    @Transactional(readOnly = true)
    public MemberPrivacyDto.SummaryResponse getSummary(Member member) {
        Map<MemberConsent.ConsentType, MemberConsent> consents = consentMap(member.getMemberId());
        return new MemberPrivacyDto.SummaryResponse(
                LocalDateTime.now(),
                consentResponses(consents),
                retentionPolicy(),
                exportIncludes()
        );
    }

    public MemberPrivacyDto.ConsentUpdateResponse updateConsent(Member member, MemberPrivacyDto.ConsentUpdateRequest request) {
        MemberConsent.ConsentType consentType = parseConsentType(request.getConsentType());
        boolean granted = Boolean.TRUE.equals(request.getGranted());
        if (consentType.isRequired() && !granted) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }

        MemberConsent consent = memberConsentRepository
                .findByMemberIdAndConsentType(member.getMemberId(), consentType)
                .orElseGet(() -> newConsent(member.getMemberId(), consentType, consentType.isRequired(), "LEGACY_ACCOUNT"));
        consent.setGrantedYn(granted);
        consent.setSource("USER_SETTING");
        MemberConsent saved = memberConsentRepository.save(consent);

        memberNotificationService.createNotification(
                member.getMemberId(),
                "PRIVACY",
                "INFO",
                "개인정보 동의 설정이 변경되었습니다.",
                saved.getConsentType().getLabel() + ": " + (saved.isGrantedYn() ? "동의" : "미동의"),
                "/app/mypage",
                "{\"consentType\":\"" + saved.getConsentType().name() + "\"}"
        );

        return new MemberPrivacyDto.ConsentUpdateResponse(toConsentResponse(saved));
    }

    @Transactional(readOnly = true)
    public MemberPrivacyDto.ExportResponse exportData(Member member) {
        Map<MemberConsent.ConsentType, MemberConsent> consents = consentMap(member.getMemberId());
        PageRequest pageRequest = PageRequest.of(0, EXPORT_ITEM_LIMIT);
        Page<Board> boardPage = boardRepository.findByMemberOrderByCreatedAtDescBoardIdDesc(member, pageRequest);
        Page<Comment> commentPage = commentRepository.findByMemberOrderByCreatedAtDescCommentIdDesc(member, pageRequest);

        return new MemberPrivacyDto.ExportResponse(
                LocalDateTime.now(),
                toProfileExport(member),
                consentResponses(consents),
                new MemberPrivacyDto.ContentExport(
                        boardPage.getContent().stream().map(this::toBoardExport).collect(Collectors.toList()),
                        commentPage.getContent().stream().map(this::toCommentExport).collect(Collectors.toList()),
                        EXPORT_ITEM_LIMIT,
                        boardPage.hasNext() || commentPage.hasNext()
                ),
                retentionPolicy()
        );
    }

    private Map<MemberConsent.ConsentType, MemberConsent> consentMap(long memberId) {
        Map<MemberConsent.ConsentType, MemberConsent> map = new EnumMap<>(MemberConsent.ConsentType.class);
        memberConsentRepository.findByMemberIdOrderByConsentTypeAsc(memberId)
                .forEach(consent -> map.put(consent.getConsentType(), consent));

        Arrays.stream(MemberConsent.ConsentType.values()).forEach(type -> {
            if (!map.containsKey(type)) {
                map.put(type, newConsent(memberId, type, type.isRequired(), type.isRequired() ? "LEGACY_ACCOUNT" : "DEFAULT"));
            }
        });
        return map;
    }

    private MemberConsent newConsent(long memberId, MemberConsent.ConsentType consentType, boolean granted, String source) {
        MemberConsent consent = new MemberConsent();
        consent.setMemberId(memberId);
        consent.setConsentType(consentType);
        consent.setGrantedYn(granted);
        consent.setSource(source);
        return consent;
    }

    private List<MemberPrivacyDto.ConsentResponse> consentResponses(Map<MemberConsent.ConsentType, MemberConsent> consents) {
        return Arrays.stream(MemberConsent.ConsentType.values())
                .map(consents::get)
                .map(this::toConsentResponse)
                .collect(Collectors.toList());
    }

    private MemberPrivacyDto.ConsentResponse toConsentResponse(MemberConsent consent) {
        return new MemberPrivacyDto.ConsentResponse(
                consent.getConsentType().name(),
                consent.getConsentType().getLabel(),
                consent.getConsentType().isRequired(),
                consent.isGrantedYn(),
                consent.getSource(),
                consent.getModifiedAt()
        );
    }

    private MemberPrivacyDto.ProfileExport toProfileExport(Member member) {
        return new MemberPrivacyDto.ProfileExport(
                member.getMemberId(),
                member.getEmail(),
                member.getName(),
                member.getPhone(),
                member.getAddress(),
                member.getMemberStatus() == null ? null : member.getMemberStatus().name(),
                member.getAuthProvider() == null ? null : member.getAuthProvider().name(),
                member.getPoint(),
                member.getBoardCount(),
                member.getCommentCount(),
                member.getCreatedAt(),
                member.getModifiedAt()
        );
    }

    private MemberPrivacyDto.BoardExport toBoardExport(Board board) {
        return new MemberPrivacyDto.BoardExport(
                board.getBoardId(),
                board.getKindOfBoard() == null ? null : board.getKindOfBoard().name(),
                board.getTitle(),
                board.getContents(),
                board.isHiddenYn(),
                board.getLikeCount(),
                board.getViewCount(),
                board.getCreatedAt(),
                board.getModifiedAt()
        );
    }

    private MemberPrivacyDto.CommentExport toCommentExport(Comment comment) {
        Board board = comment.getBoard();
        return new MemberPrivacyDto.CommentExport(
                comment.getCommentId(),
                board == null ? null : board.getBoardId(),
                comment.getContents(),
                comment.isHiddenYn(),
                comment.getLikeCount(),
                comment.getCreatedAt(),
                comment.getModifiedAt()
        );
    }

    private MemberConsent.ConsentType parseConsentType(String rawConsentType) {
        try {
            return MemberConsent.ConsentType.valueOf(String.valueOf(rawConsentType).trim().toUpperCase(Locale.ROOT));
        } catch (RuntimeException e) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
    }

    private List<String> exportIncludes() {
        return List.of("profile", "consents", "boards", "comments", "retentionPolicy");
    }

    private List<MemberPrivacyDto.RetentionPolicyItem> retentionPolicy() {
        return List.of(
                new MemberPrivacyDto.RetentionPolicyItem(
                        "계정 정보",
                        "회원 탈퇴 시 비활성화, 법령상 보존 필요 기간 이후 파기",
                        "로그인 식별, 보안 사고 대응, 재가입 이력 정합성을 위해 필요한 최소 정보를 보관합니다."
                ),
                new MemberPrivacyDto.RetentionPolicyItem(
                        "게시글과 댓글",
                        "사용자 삭제 또는 운영 정책에 따른 처리 시까지",
                        "커뮤니티 맥락 보존과 신고/분쟁 대응을 위해 작성 내역과 처리 상태를 함께 관리합니다."
                ),
                new MemberPrivacyDto.RetentionPolicyItem(
                        "인증/보안 기록",
                        "보안 목적 달성 후 또는 법령상 보존 기간 만료 후 파기",
                        "리프레시 세션, 비밀번호 이력, MFA 기록은 계정 보호와 부정 이용 방지를 위해 제한적으로 처리합니다."
                ),
                new MemberPrivacyDto.RetentionPolicyItem(
                        "선택 동의",
                        "동의 철회 또는 계정 종료 시까지",
                        "맞춤 광고 등 선택 항목은 사용자가 언제든 변경할 수 있습니다."
                )
        );
    }
}
