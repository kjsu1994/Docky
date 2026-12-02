package community.admin.notification.repository;

import community.admin.notification.entity.AdminNotification;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface AdminNotificationRepository extends JpaRepository<AdminNotification, Long> {
    Page<AdminNotification> findByReadYnOrderByCreatedAtDescNotificationIdDesc(boolean readYn, Pageable pageable);
    Page<AdminNotification> findByNotificationTypeAndReadYnOrderByCreatedAtDescNotificationIdDesc(String notificationType, boolean readYn, Pageable pageable);
    Page<AdminNotification> findByNotificationTypeOrderByCreatedAtDescNotificationIdDesc(String notificationType, Pageable pageable);
    Page<AdminNotification> findAllByOrderByCreatedAtDescNotificationIdDesc(Pageable pageable);
    long countByReadYn(boolean readYn);

    // ALL 통합 감사 풀 조회에서 불필요한 COUNT(*)를 생략한다.
    @Query("select n from AdminNotification n where n.notificationType = :notificationType order by n.createdAt desc, n.notificationId desc")
    List<AdminNotification> findRecentByNotificationTypeForAudit(@Param("notificationType") String notificationType, Pageable pageable);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update AdminNotification n set n.readYn = true where n.readYn = false")
    int markUnreadAsRead();
}
