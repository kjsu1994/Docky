package community.admin.sanction.repository;

import community.admin.sanction.entity.AdminSanction;
import community.member.entity.Member;
import community.member.repository.MemberRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@ActiveProfiles("test")
class AdminSanctionRepositoryTest {

    @Autowired
    private AdminSanctionRepository adminSanctionRepository;

    @Autowired
    private MemberRepository memberRepository;

    @Test
    void currentActiveListReturnsOnlyLatestCurrentSanctionPerMember() {
        LocalDateTime now = LocalDateTime.now();
        Member first = memberRepository.save(member("sanction-a@test.com", "제재 회원 A"));
        Member second = memberRepository.save(member("sanction-b@test.com", "제재 회원 B"));

        AdminSanction firstOld = adminSanctionRepository.save(sanction(first, "이전 활성 제재", now.minusDays(5), null));
        AdminSanction secondCurrent = adminSanctionRepository.save(sanction(second, "다른 회원 활성 제재", now.minusDays(3), null));
        AdminSanction firstLatest = adminSanctionRepository.save(sanction(first, "최신 활성 제재", now.minusDays(1), null));
        adminSanctionRepository.save(sanction(first, "미래 제재", now.plusDays(1), null));
        adminSanctionRepository.save(sanction(first, "만료 제재", now.minusDays(10), now.minusDays(2)));
        adminSanctionRepository.flush();

        Page<AdminSanction> result = adminSanctionRepository.findCurrentActiveLatestByMember(
                AdminSanction.SanctionStatus.ACTIVE,
                now,
                PageRequest.of(0, 10)
        );

        assertThat(result.getTotalElements()).isEqualTo(2);
        assertThat(result.getContent())
                .extracting(AdminSanction::getSanctionId)
                .containsExactly(firstLatest.getSanctionId(), secondCurrent.getSanctionId());
        assertThat(result.getContent())
                .extracting(AdminSanction::getSanctionId)
                .doesNotContain(firstOld.getSanctionId());
    }

    @Test
    void currentActiveListKeepsDatabasePaginationMetadata() {
        LocalDateTime now = LocalDateTime.now();
        Member first = memberRepository.save(member("page-sanction-a@test.com", "페이지 회원 A"));
        Member second = memberRepository.save(member("page-sanction-b@test.com", "페이지 회원 B"));
        adminSanctionRepository.save(sanction(first, "활성 제재 A", now.minusDays(2), null));
        adminSanctionRepository.save(sanction(second, "활성 제재 B", now.minusDays(1), null));
        adminSanctionRepository.flush();

        Page<AdminSanction> result = adminSanctionRepository.findCurrentActiveLatestByMember(
                AdminSanction.SanctionStatus.ACTIVE,
                now,
                PageRequest.of(0, 1)
        );

        assertThat(result.getContent()).hasSize(1);
        assertThat(result.getTotalElements()).isEqualTo(2);
        assertThat(result.getTotalPages()).isEqualTo(2);
    }

    @Test
    void auditListOrdersReleasedSanctionsByReleaseTimeBeforeCreatedTime() {
        LocalDateTime now = LocalDateTime.now();
        Member releasedMember = memberRepository.save(member("audit-released@test.com", "Audit Released"));
        Member activeMember = memberRepository.save(member("audit-active@test.com", "Audit Active"));

        AdminSanction released = adminSanctionRepository.save(sanction(
                releasedMember,
                "old active sanction",
                now.minusDays(10),
                null
        ));
        released.setSanctionStatus(AdminSanction.SanctionStatus.RELEASED);
        released.setReleaseReason("appeal accepted");
        released.setReleasedByEmail("admin@test.com");
        released.setReleasedAt(now.plusDays(1));
        adminSanctionRepository.save(released);
        adminSanctionRepository.save(sanction(activeMember, "new active sanction", now.minusHours(1), null));
        adminSanctionRepository.flush();

        Page<AdminSanction> result = adminSanctionRepository.findAllForAuditOrderByActionAtDesc(PageRequest.of(0, 10));

        assertThat(result.getContent()).hasSizeGreaterThanOrEqualTo(2);
        assertThat(result.getContent().get(0).getTargetMember().getEmail()).isEqualTo("audit-released@test.com");
        assertThat(result.getContent().get(0).getReleasedAt()).isEqualTo(released.getReleasedAt());
    }

    private Member member(String email, String name) {
        Member member = new Member();
        member.setEmail(email);
        member.setName(name);
        member.setPassword("encoded-password");
        member.setRoles(List.of("ROLE_USER"));
        return member;
    }

    private AdminSanction sanction(Member target, String reason, LocalDateTime startsAt, LocalDateTime endsAt) {
        AdminSanction sanction = new AdminSanction();
        sanction.setTargetMember(target);
        sanction.setSanctionType(AdminSanction.SanctionType.ACCOUNT_SUSPEND);
        sanction.setSanctionStatus(AdminSanction.SanctionStatus.ACTIVE);
        sanction.setReason(reason);
        sanction.setStartsAt(startsAt);
        sanction.setEndsAt(endsAt);
        return sanction;
    }
}
