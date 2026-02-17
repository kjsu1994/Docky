package community.member.repository;

import community.member.entity.Member;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

// DB에서 email로 사용자 정보 모두 조회
public interface MemberRepository extends JpaRepository<Member, Long> {
    Optional<Member> findByEmail(String email);

    // 회원 상태(활성/탈퇴)별 집계를 명시적 JPQL로 조회
    @Query("select count(m) " +
            "from Member m " +
            "where m.memberStatus = :memberStatus")
    long countByMemberStatus(@Param("memberStatus") Member.MemberStatus memberStatus);
}
