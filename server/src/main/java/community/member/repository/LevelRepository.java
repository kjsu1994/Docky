package community.member.repository;

import community.member.entity.Level;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LevelRepository extends JpaRepository<Level, Long> {
    Level findByMemberMemberId(long memberId);
}
