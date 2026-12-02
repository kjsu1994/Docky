package community.member.repository;

import community.member.entity.Member;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import javax.persistence.LockModeType;
import java.util.List;
import java.util.Optional;

// DB에서 email로 사용자 정보 모두 조회
public interface MemberRepository extends JpaRepository<Member, Long> {
    Optional<Member> findByEmail(String email);

    @EntityGraph(attributePaths = {"level", "roles"})
    @Query("select m from Member m where m.email = :email")
    Optional<Member> findWithLevelByEmail(@Param("email") String email);

    boolean existsByEmail(String email);
    List<Member> findByNameAndPhoneAndMemberStatus(String name, String phone, Member.MemberStatus memberStatus);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from Member m where m.memberId = :memberId")
    Optional<Member> findByIdForUpdate(@Param("memberId") long memberId);

    // 이름 또는 이메일로 회원 검색 (페이징 지원)
    Page<Member> findByNameContainingOrEmailContaining(String name, String email, Pageable pageable);
    Page<Member> findByNameContaining(String name, Pageable pageable);

    // 회원 상태(활성/탈퇴)별 집계를 명시적 JPQL로 조회
    @Query("select count(m) " +
            "from Member m " +
            "where m.memberStatus = :memberStatus")
    long countByMemberStatus(@Param("memberStatus") Member.MemberStatus memberStatus);

    // 대시보드 통계 요약에서 member 테이블 3중 풀스캔 대신 단일 GROUP BY로 상태별 건수를 집계한다.
    @Query("select m.memberStatus, count(m) from Member m group by m.memberStatus")
    List<Object[]> countGroupedByMemberStatus();

    @Query("select count(distinct m) " +
            "from Member m join m.roles role " +
            "where m.memberStatus = :memberStatus " +
            "and role = :role")
    long countByMemberStatusAndRole(@Param("memberStatus") Member.MemberStatus memberStatus,
                                    @Param("role") String role);
}
