package community.auth.refreshtoken;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken,Long> {
    Optional<RefreshToken> findByRefreshToken(String refreshToken);

    List<RefreshToken> findByMemberIdAndRevokedAtIsNullOrderByLastUsedAtDescRefreshTokenIdDesc(Long memberId);

    Optional<RefreshToken> findByMemberIdAndSessionIdAndRevokedAtIsNull(Long memberId, String sessionId);

    @Modifying
    @Query("update RefreshToken token "
            + "set token.revokedAt = :revokedAt "
            + "where token.memberId = :memberId "
            + "and token.revokedAt is null "
            + "and (:currentRefreshToken is null or token.refreshToken <> :currentRefreshToken)")
    int revokeActiveTokensExcept(@Param("memberId") Long memberId,
                                 @Param("currentRefreshToken") String currentRefreshToken,
                                 @Param("revokedAt") LocalDateTime revokedAt);
}

