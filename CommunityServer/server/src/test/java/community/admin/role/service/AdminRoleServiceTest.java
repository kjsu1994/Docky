package community.admin.role.service;

import community.admin.notification.service.AdminNotificationService;
import community.admin.role.dto.AdminRoleDto;
import community.admin.role.entity.AdminRoleAudit;
import community.admin.role.repository.AdminRoleAuditRepository;
import community.member.entity.Member;
import community.member.repository.MemberRepository;
import community.member.service.MemberService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AdminRoleServiceTest {

    @Test
    void roleUpdateCountsRoleHoldersInDatabaseInsteadOfLoadingEveryMember() {
        MemberRepository memberRepository = mock(MemberRepository.class);
        MemberService memberService = mock(MemberService.class);
        AdminRoleAuditRepository adminRoleAuditRepository = mock(AdminRoleAuditRepository.class);
        AdminNotificationService adminNotificationService = mock(AdminNotificationService.class);
        AdminRoleService service = new AdminRoleService(
                memberRepository,
                memberService,
                adminRoleAuditRepository,
                adminNotificationService
        );

        Member actor = member(1L, "master@test.com", List.of("ROLE_MASTER", "ROLE_USER"));
        Member target = member(2L, "admin@test.com", List.of("ROLE_ADMIN", "ROLE_USER"));
        AdminRoleDto.RoleUpdateRequest request = roleUpdateRequest(List.of("ROLE_USER"), "scale test");

        when(memberService.loginMemberFindByToken()).thenReturn(actor);
        when(memberService.findVerifiedMember(2L)).thenReturn(target);
        when(memberRepository.countByMemberStatusAndRole(Member.MemberStatus.MEMBER_ACTIVE, "ROLE_ADMIN")).thenReturn(2L);
        when(memberRepository.save(target)).thenReturn(target);
        when(adminRoleAuditRepository.save(any(AdminRoleAudit.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service.updateMemberRoles(2L, request);

        verify(memberRepository).countByMemberStatusAndRole(Member.MemberStatus.MEMBER_ACTIVE, "ROLE_ADMIN");
        verify(memberRepository, never()).findAll();
        verify(memberRepository).save(target);
        verify(adminNotificationService).createNotification(
                eq("MEMBER_ROLE_CHANGED"),
                eq("MEDIUM"),
                any(String.class),
                any(String.class),
                eq("/app/admin/anomalies"),
                eq("{\"targetMemberId\":2}")
        );
    }

    @Test
    void roleMemberSearchNormalizesKeywordBeforeRepositorySearch() {
        MemberRepository memberRepository = mock(MemberRepository.class);
        AdminRoleService service = new AdminRoleService(
                memberRepository,
                mock(MemberService.class),
                mock(AdminRoleAuditRepository.class),
                mock(AdminNotificationService.class)
        );
        String rawKeyword = "  Admin   USER   " + "a".repeat(100);
        String expectedKeyword = MemberService.normalizeSearchKeyword(rawKeyword);

        when(memberRepository.findByNameContainingOrEmailContaining(eq(expectedKeyword), eq(expectedKeyword), any()))
                .thenReturn(new PageImpl<>(List.of()));

        service.getRoleMembers(rawKeyword, 1, 20);

        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(memberRepository).findByNameContainingOrEmailContaining(eq(expectedKeyword), eq(expectedKeyword), pageableCaptor.capture());
        assertMemberIdDescending(pageableCaptor.getValue());
        verify(memberRepository, never()).findAll(any(Pageable.class));
    }

    @Test
    void roleMemberListUsesStableMemberIdSort() {
        MemberRepository memberRepository = mock(MemberRepository.class);
        AdminRoleService service = new AdminRoleService(
                memberRepository,
                mock(MemberService.class),
                mock(AdminRoleAuditRepository.class),
                mock(AdminNotificationService.class)
        );
        when(memberRepository.findAll(any(Pageable.class))).thenReturn(new PageImpl<>(List.of()));

        service.getRoleMembers(null, 1, 20);

        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(memberRepository).findAll(pageableCaptor.capture());
        assertMemberIdDescending(pageableCaptor.getValue());
    }

    private AdminRoleDto.RoleUpdateRequest roleUpdateRequest(List<String> roles, String reason) {
        AdminRoleDto.RoleUpdateRequest request = new AdminRoleDto.RoleUpdateRequest();
        ReflectionTestUtils.setField(request, "roles", roles);
        ReflectionTestUtils.setField(request, "reason", reason);
        return request;
    }

    private Member member(long memberId, String email, List<String> roles) {
        Member member = new Member();
        member.setMemberId(memberId);
        member.setEmail(email);
        member.setName(email);
        member.setRoles(roles);
        return member;
    }

    private void assertMemberIdDescending(Pageable pageable) {
        Sort.Order memberIdOrder = pageable.getSort().getOrderFor("memberId");
        assertThat(memberIdOrder).isNotNull();
        assertThat(memberIdOrder.getDirection()).isEqualTo(Sort.Direction.DESC);
    }
}
