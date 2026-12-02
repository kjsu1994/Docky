package community.admin.role.entity;

import community.config.AuditingFields;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import javax.persistence.*;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "ADMIN_ROLE_AUDIT_TB", indexes = {
        @Index(name = "idx_admin_role_audit_created_id", columnList = "createdAt, role_audit_id")
})
public class AdminRoleAudit extends AuditingFields {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "admin_role_audit_seq")
    @SequenceGenerator(name = "admin_role_audit_seq", sequenceName = "ADMIN_ROLE_AUDIT_SEQ", allocationSize = 1)
    @Column(name = "role_audit_id")
    private Long roleAuditId;

    @Column(name = "target_member_id", nullable = false)
    private Long targetMemberId;

    @Column(name = "target_email", nullable = false, length = 100)
    private String targetEmail;

    @Column(name = "before_roles", nullable = false, length = 500)
    private String beforeRoles;

    @Column(name = "after_roles", nullable = false, length = 500)
    private String afterRoles;

    @Column(name = "change_reason", length = 300)
    private String changeReason;

    @Column(name = "changed_by_member_id", nullable = false)
    private Long changedByMemberId;

    @Column(name = "changed_by_email", nullable = false, length = 100)
    private String changedByEmail;
}
