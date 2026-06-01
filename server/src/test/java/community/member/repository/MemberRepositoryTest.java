package community.member.repository;

import community.member.entity.Member;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@ActiveProfiles("test")
class MemberRepositoryTest {

    @Autowired
    private MemberRepository memberRepository;

    @Test
    void countsActiveMembersByElementCollectionRole() {
        memberRepository.save(member("active-admin@test.com", Member.MemberStatus.MEMBER_ACTIVE, List.of("ROLE_ADMIN", "ROLE_USER")));
        memberRepository.save(member("active-master@test.com", Member.MemberStatus.MEMBER_ACTIVE, List.of("ROLE_MASTER", "ROLE_USER")));
        memberRepository.save(member("quit-admin@test.com", Member.MemberStatus.MEMBER_QUIT, List.of("ROLE_ADMIN", "ROLE_USER")));
        memberRepository.flush();

        long activeAdmins = memberRepository.countByMemberStatusAndRole(Member.MemberStatus.MEMBER_ACTIVE, "ROLE_ADMIN");
        long activeMasters = memberRepository.countByMemberStatusAndRole(Member.MemberStatus.MEMBER_ACTIVE, "ROLE_MASTER");

        assertThat(activeAdmins).isEqualTo(1);
        assertThat(activeMasters).isEqualTo(1);
    }

    private Member member(String email, Member.MemberStatus status, List<String> roles) {
        Member member = new Member();
        member.setEmail(email);
        member.setName(email);
        member.setPassword("encoded-password");
        member.setMemberStatus(status);
        member.setRoles(roles);
        return member;
    }
}
