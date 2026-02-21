package community.admin.role.entity;

import static com.querydsl.core.types.PathMetadataFactory.*;

import com.querydsl.core.types.dsl.*;

import com.querydsl.core.types.PathMetadata;
import javax.annotation.processing.Generated;
import com.querydsl.core.types.Path;


/**
 * QAdminRoleAudit is a Querydsl query type for AdminRoleAudit
 */
@Generated("com.querydsl.codegen.DefaultEntitySerializer")
public class QAdminRoleAudit extends EntityPathBase<AdminRoleAudit> {

    private static final long serialVersionUID = -453258259L;

    public static final QAdminRoleAudit adminRoleAudit = new QAdminRoleAudit("adminRoleAudit");

    public final community.config.QAuditingFields _super = new community.config.QAuditingFields(this);

    public final StringPath afterRoles = createString("afterRoles");

    public final StringPath beforeRoles = createString("beforeRoles");

    public final StringPath changedByEmail = createString("changedByEmail");

    public final NumberPath<Long> changedByMemberId = createNumber("changedByMemberId", Long.class);

    public final StringPath changeReason = createString("changeReason");

    //inherited
    public final DateTimePath<java.time.LocalDateTime> createdAt = _super.createdAt;

    //inherited
    public final DateTimePath<java.time.LocalDateTime> modifiedAt = _super.modifiedAt;

    public final NumberPath<Long> roleAuditId = createNumber("roleAuditId", Long.class);

    public final StringPath targetEmail = createString("targetEmail");

    public final NumberPath<Long> targetMemberId = createNumber("targetMemberId", Long.class);

    public QAdminRoleAudit(String variable) {
        super(AdminRoleAudit.class, forVariable(variable));
    }

    public QAdminRoleAudit(Path<? extends AdminRoleAudit> path) {
        super(path.getType(), path.getMetadata());
    }

    public QAdminRoleAudit(PathMetadata metadata) {
        super(AdminRoleAudit.class, metadata);
    }

}

