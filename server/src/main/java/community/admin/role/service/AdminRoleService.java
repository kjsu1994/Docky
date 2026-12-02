package community.admin.role.service;

import community.admin.notification.service.AdminNotificationService;
import community.admin.role.dto.AdminRoleDto;
import community.admin.role.entity.AdminRoleAudit;
import community.admin.role.repository.AdminRoleAuditRepository;
import community.auth.service.MemberAuthCacheService;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.member.entity.Member;
import community.member.repository.MemberRepository;
import community.member.service.MemberService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional
public class AdminRoleService {

    private static final String ROLE_USER = "ROLE_USER";
    private static final String ROLE_ADMIN = "ROLE_ADMIN";
    private static final String ROLE_MASTER = "ROLE_MASTER";
    private static final int PAGE_SIZE_MAX = 50;
    private static final Set<String> ALLOWED_ROLES = Set.of(ROLE_USER, ROLE_ADMIN, ROLE_MASTER);
    private static final Sort ROLE_MEMBER_SORT = Sort.by(Sort.Direction.DESC, "memberId");

    private final MemberRepository memberRepository;
    private final MemberService memberService;
    private final AdminRoleAuditRepository adminRoleAuditRepository;
    private final AdminNotificationService adminNotificationService;

    @Autowired(required = false)
    private MemberAuthCacheService memberAuthCacheService;

    @Transactional(readOnly = true)
    public AdminRoleDto.RoleMemberPageResponse getRoleMembers(String keyword, int page, int size) {
        Pageable pageable = roleMemberPageRequest(page, size);
        String normalizedKeyword = MemberService.normalizeSearchKeyword(keyword);
        Page<Member> result = normalizedKeyword != null
                ? memberRepository.findByNameContainingOrEmailContaining(normalizedKeyword, normalizedKeyword, pageable)
                : memberRepository.findAll(pageable);

        List<AdminRoleDto.RoleMemberResponse> items = result.getContent().stream()
                .map(this::toRoleMemberResponse)
                .collect(Collectors.toList());

        return new AdminRoleDto.RoleMemberPageResponse(
                items,
                responsePage(pageable),
                pageable.getPageSize(),
                result.getTotalElements(),
                result.getTotalPages()
        );
    }

    public AdminRoleDto.RoleUpdateResponse updateMemberRoles(long memberId, AdminRoleDto.RoleUpdateRequest request) {
        Member actor = memberService.loginMemberFindByToken();
        Member target = memberService.findVerifiedMember(memberId);

        if (!isMaster(actor)) {
            throw new BusinessLogicException(ExceptionCode.ACCESS_DENIED);
        }

        List<String> beforeRoles = sortRoles(target.getRoles());
        List<String> afterRoles = normalizeRoles(request.getRoles());

        // 관리자 자기 자신이 admin 권한을 제거하는 사고를 방지한다.
        if (actor.getMemberId() == target.getMemberId()
                && beforeRoles.contains(ROLE_ADMIN)
                && !afterRoles.contains(ROLE_ADMIN)) {
            throw new BusinessLogicException(ExceptionCode.ACCESS_DENIED);
        }

        // 자기 자신의 MASTER 권한 제거를 막아 운영 계정 잠금을 방지한다.
        if (actor.getMemberId() == target.getMemberId()
                && beforeRoles.contains(ROLE_MASTER)
                && !afterRoles.contains(ROLE_MASTER)) {
            throw new BusinessLogicException(ExceptionCode.ACCESS_DENIED);
        }

        // 마지막 관리자 계정의 admin 권한 제거를 막아 운영 잠금을 방지한다.
        if (beforeRoles.contains(ROLE_ADMIN) && !afterRoles.contains(ROLE_ADMIN) && isLastActiveRoleHolder(ROLE_ADMIN)) {
            throw new BusinessLogicException(ExceptionCode.ACCESS_DENIED);
        }
        if (beforeRoles.contains(ROLE_MASTER) && !afterRoles.contains(ROLE_MASTER) && isLastActiveRoleHolder(ROLE_MASTER)) {
            throw new BusinessLogicException(ExceptionCode.ACCESS_DENIED);
        }

        target.setRoles(afterRoles);
        Member savedTarget = memberRepository.save(target);
        if (memberAuthCacheService != null) {
            memberAuthCacheService.evict(savedTarget.getEmail());
        }

        AdminRoleAudit audit = new AdminRoleAudit();
        audit.setTargetMemberId(savedTarget.getMemberId());
        audit.setTargetEmail(savedTarget.getEmail());
        audit.setBeforeRoles(String.join(",", beforeRoles));
        audit.setAfterRoles(String.join(",", afterRoles));
        audit.setChangeReason(request.getReason());
        audit.setChangedByMemberId(actor.getMemberId());
        audit.setChangedByEmail(actor.getEmail());
        AdminRoleAudit savedAudit = adminRoleAuditRepository.save(audit);

        adminNotificationService.createNotification(
                "MEMBER_ROLE_CHANGED",
                "MEDIUM",
                "권한 변경",
                "회원(" + savedTarget.getEmail() + ") 권한이 변경되었습니다.",
                "/app/admin/anomalies",
                "{\"targetMemberId\":" + savedTarget.getMemberId() + "}"
        );

        return new AdminRoleDto.RoleUpdateResponse(
                savedTarget.getMemberId(),
                savedTarget.getEmail(),
                beforeRoles,
                afterRoles,
                request.getReason(),
                actor.getEmail(),
                savedAudit.getCreatedAt()
        );
    }

    @Transactional(readOnly = true)
    public AdminRoleDto.RoleAuditPageResponse getRoleAudits(int page, int size) {
        Pageable pageable = pageRequest(page, size);
        Page<AdminRoleAudit> result = adminRoleAuditRepository.findAllByOrderByCreatedAtDescRoleAuditIdDesc(pageable);

        List<AdminRoleDto.RoleAuditResponse> items = result.getContent().stream()
                .map(audit -> new AdminRoleDto.RoleAuditResponse(
                        audit.getRoleAuditId(),
                        audit.getTargetMemberId(),
                        audit.getTargetEmail(),
                        audit.getBeforeRoles(),
                        audit.getAfterRoles(),
                        audit.getChangeReason(),
                        audit.getChangedByMemberId(),
                        audit.getChangedByEmail(),
                        audit.getCreatedAt()
                ))
                .collect(Collectors.toList());

        return new AdminRoleDto.RoleAuditPageResponse(
                items,
                responsePage(pageable),
                pageable.getPageSize(),
                result.getTotalElements(),
                result.getTotalPages()
        );
    }

    private AdminRoleDto.RoleMemberResponse toRoleMemberResponse(Member member) {
        return new AdminRoleDto.RoleMemberResponse(
                member.getMemberId(),
                member.getEmail(),
                member.getName(),
                member.getMemberStatus().name(),
                sortRoles(member.getRoles())
        );
    }

    private List<String> normalizeRoles(List<String> roles) {
        if (roles == null || roles.isEmpty()) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }

        List<String> normalized = roles.stream()
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(value -> !value.isEmpty())
                .map(String::toUpperCase)
                .distinct()
                .collect(Collectors.toList());

        if (normalized.isEmpty() || normalized.stream().anyMatch(role -> !ALLOWED_ROLES.contains(role))) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        if (!normalized.contains(ROLE_USER)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }

        return sortRoles(normalized);
    }

    private List<String> sortRoles(List<String> roles) {
        if (roles == null) return new ArrayList<>();
        return roles.stream().sorted().collect(Collectors.toList());
    }

    private boolean isLastActiveRoleHolder(String role) {
        return memberRepository.countByMemberStatusAndRole(Member.MemberStatus.MEMBER_ACTIVE, role) <= 1;
    }

    private boolean isMaster(Member member) {
        return member.getRoles() != null && member.getRoles().contains(ROLE_MASTER);
    }

    private Pageable pageRequest(int page, int size) {
        int safePage = Math.max(1, page);
        int safeSize = Math.min(Math.max(1, size), PAGE_SIZE_MAX);
        return PageRequest.of(safePage - 1, safeSize);
    }

    private Pageable roleMemberPageRequest(int page, int size) {
        int safePage = Math.max(1, page);
        int safeSize = Math.min(Math.max(1, size), PAGE_SIZE_MAX);
        return PageRequest.of(safePage - 1, safeSize, ROLE_MEMBER_SORT);
    }

    private int responsePage(Pageable pageable) {
        return pageable.getPageNumber() + 1;
    }
}
