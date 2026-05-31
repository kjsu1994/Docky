package community.admin.notification.repository;

import community.admin.notification.entity.AdminNotification;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface AdminNotificationRepository extends JpaRepository<AdminNotification, Long> {
    Page<AdminNotification> findByReadYnOrderByCreatedAtDesc(boolean readYn, Pageable pageable);
    Page<AdminNotification> findByNotificationTypeAndReadYnOrderByCreatedAtDesc(String notificationType, boolean readYn, Pageable pageable);
    Page<AdminNotification> findAllByOrderByCreatedAtDesc(Pageable pageable);
    long countByReadYn(boolean readYn);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update AdminNotification n set n.readYn = true where n.readYn = false")
    int markUnreadAsRead();
}
