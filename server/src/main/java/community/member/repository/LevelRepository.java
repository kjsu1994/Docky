package community.member.repository;

import community.member.entity.Level;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface LevelRepository extends JpaRepository<Level, Long> {
    Level findByMemberMemberId(long memberId);

    // Level.member의 @NotFound(IGNORE)로 인한 N+1 Member(+roles) 조회를 방지하는 경량 랭킹 프로젝션
    @Query(
            value = "select l.levelId as levelId, m.memberId as memberId, l.userName as userName, " +
                    "m.profileUrl as profileUrl, l.level as level, l.levelExp as levelExp, " +
                    "l.totalExp as totalExp, l.requiredExp as requiredExp " +
                    "from Level l left join l.member m",
            countQuery = "select count(l) from Level l"
    )
    Page<LevelRankProjection> findRankRows(Pageable pageable);

    interface LevelRankProjection {
        Long getLevelId();
        Long getMemberId();
        String getUserName();
        String getProfileUrl();
        int getLevel();
        int getLevelExp();
        int getTotalExp();
        int getRequiredExp();
    }
}
