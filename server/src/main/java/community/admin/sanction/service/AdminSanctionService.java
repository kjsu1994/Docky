package community.admin.sanction.service;

import community.admin.notification.service.AdminNotificationService;
import community.admin.sanction.dto.AdminSanctionDto;
import community.admin.sanction.entity.AdminSanction;
import community.admin.sanction.repository.AdminSanctionRepository;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.member.entity.Member;
import community.member.repository.MemberRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional
public class AdminSanctionService {

    private final AdminSanctionRepository adminSanctionRepository;
    private final MemberRepository memberRepository;
    private final AdminNotificationService adminNotificationService;

    public AdminSanctionDto.Response createSanction(AdminSanctionDto.CreateRequest request) {
        Member actor = findLoginMember();
        Member target = memberRepository.findById(request.getMemberId())
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.MEMBER_NOT_FOUND));

        AdminSanction sanction = new AdminSanction();
        sanction.setTargetMember(target);
        sanction.setSanctionType(AdminSanction.SanctionType.ACCOUNT_SUSPEND);
        sanction.setSanctionStatus(AdminSanction.SanctionStatus.ACTIVE);
        sanction.setReason(request.getReason());
        sanction.setStartsAt(LocalDateTime.now());
        sanction.setEndsAt(request.getDays() == null || request.getDays() <= 0
                ? null
                : LocalDateTime.now().plusDays(request.getDays()));

        AdminSanction saved = adminSanctionRepository.save(sanction);

        adminNotificationService.createNotification(
                "MEMBER_SANCTION_CREATED",
                "HIGH",
                "회원 제재 등록",
                "member=" + target.getEmail() + ", reason=" + request.getReason(),
                "/app/admin/anomalies",
                "{\"sanctionId\":" + saved.getSanctionId() + "}"
        );

        return toResponse(saved);
    }

    public AdminSanctionDto.Response releaseSanction(long sanctionId, AdminSanctionDto.ReleaseRequest request) {
        Member actor = findLoginMember();
        AdminSanction sanction = adminSanctionRepository.findById(sanctionId)
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.NOT_ACCEPTABLE));

        sanction.setSanctionStatus(AdminSanction.SanctionStatus.RELEASED);
        sanction.setReleaseReason(request.getReason());
        sanction.setReleasedByMemberId(actor.getMemberId());
        sanction.setReleasedByEmail(actor.getEmail());
        sanction.setReleasedAt(LocalDateTime.now());

        AdminSanction saved = adminSanctionRepository.save(sanction);
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public AdminSanctionDto.PageResponse getSanctions(String status, int page, int size) {
        Pageable pageable = PageRequest.of(Math.max(0, page - 1), size);
        Page<AdminSanction> result;
        if (status == null || status.isBlank() || "ALL".equalsIgnoreCase(status)) {
            result = adminSanctionRepository.findAllByOrderByCreatedAtDesc(pageable);
        } else {
            result = adminSanctionRepository.findBySanctionStatusOrderByCreatedAtDesc(
                    AdminSanction.SanctionStatus.valueOf(status.toUpperCase()),
                    pageable
            );
        }

        List<AdminSanctionDto.Response> items = result.getContent().stream()
                .map(this::toResponse)
                .collect(Collectors.toList());

        return new AdminSanctionDto.PageResponse(items, page, size, result.getTotalElements(), result.getTotalPages());
    }

    @Transactional(readOnly = true)
    public boolean isMemberSanctionActive(long memberId) {
        LocalDateTime now = LocalDateTime.now();
        return adminSanctionRepository.existsByTargetMemberMemberIdAndSanctionStatusAndStartsAtLessThanEqualAndEndsAtGreaterThanEqual(
                memberId, AdminSanction.SanctionStatus.ACTIVE, now, now)
                || adminSanctionRepository.existsByTargetMemberMemberIdAndSanctionStatusAndStartsAtLessThanEqualAndEndsAtIsNull(
                memberId, AdminSanction.SanctionStatus.ACTIVE, now);
    }

    private Member findLoginMember() {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        return memberRepository.findByEmail(email)
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.MEMBER_NOT_FOUND));
    }

    private AdminSanctionDto.Response toResponse(AdminSanction sanction) {
        return new AdminSanctionDto.Response(
                sanction.getSanctionId(),
                sanction.getTargetMember().getMemberId(),
                sanction.getTargetMember().getEmail(),
                sanction.getSanctionType().name(),
                sanction.getSanctionStatus().name(),
                sanction.getReason(),
                sanction.getStartsAt(),
                sanction.getEndsAt(),
                sanction.getReleaseReason(),
                sanction.getReleasedByEmail(),
                sanction.getReleasedAt(),
                sanction.getCreatedAt()
        );
    }
}
