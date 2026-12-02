package community.admin.report.entity;

import community.config.AuditingFields;
import community.member.entity.Member;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import javax.persistence.*;
import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "CONTENT_REPORT_TB", indexes = {
        @Index(
                name = "idx_report_reporter_created_id",
                columnList = "reporter_member_id, createdAt, report_id"
        ),
        @Index(
                name = "idx_report_status_created_id",
                columnList = "report_status, createdAt, report_id"
        ),
        @Index(
                name = "idx_report_created_id",
                columnList = "createdAt, report_id"
        ),
        @Index(
                name = "idx_report_handled_id",
                columnList = "handled_at, report_id"
        ),
        @Index(
                name = "idx_report_duplicate_open",
                columnList = "reporter_member_id, target_type, target_id, report_status"
        ),
        @Index(
                name = "idx_report_target_created_id",
                columnList = "target_type, target_id, createdAt, report_id"
        )
})
public class ContentReport extends AuditingFields {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "content_report_seq")
    @SequenceGenerator(name = "content_report_seq", sequenceName = "CONTENT_REPORT_SEQ", allocationSize = 1)
    @Column(name = "report_id")
    private Long reportId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reporter_member_id", nullable = false)
    private Member reporter;

    @Enumerated(EnumType.STRING)
    @Column(name = "target_type", nullable = false, length = 20)
    private ReportTargetType targetType;

    @Column(name = "target_id", nullable = false)
    private Long targetId;

    @Column(name = "reason", nullable = false, length = 120)
    private String reason;

    @Lob
    @Column(name = "detail")
    private String detail;

    @Enumerated(EnumType.STRING)
    @Column(name = "report_status", nullable = false, length = 30)
    private ReportStatus reportStatus = ReportStatus.OPEN;

    @Lob
    @Column(name = "admin_note")
    private String adminNote;

    @Column(name = "handled_by", length = 100)
    private String handledBy;

    @Column(name = "handled_at")
    private LocalDateTime handledAt;

    public enum ReportTargetType {
        BOARD,
        COMMENT
    }

    public enum ReportStatus {
        OPEN,
        IN_REVIEW,
        RESOLVED,
        REJECTED
    }
}
