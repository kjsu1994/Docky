package community.notification.repository;

import community.notification.entity.MemberNotification;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface MemberNotificationRepository extends JpaRepository<MemberNotification, Long> {
    Page<MemberNotification> findByMemberIdOrderByCreatedAtDescNotificationIdDesc(Long memberId, Pageable pageable);

    Page<MemberNotification> findByMemberIdAndReadYnOrderByCreatedAtDescNotificationIdDesc(Long memberId,
                                                                                           boolean readYn,
                                                                                           Pageable pageable);

    Optional<MemberNotification> findByNotificationIdAndMemberId(Long notificationId, Long memberId);

    long countByMemberIdAndReadYn(Long memberId, boolean readYn);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update MemberNotification n set n.readYn = true where n.memberId = :memberId and n.readYn = false")
    int markUnreadAsReadByMemberId(@Param("memberId") Long memberId);
}
