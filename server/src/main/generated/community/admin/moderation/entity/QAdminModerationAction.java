package community.admin.moderation.entity;

import static com.querydsl.core.types.PathMetadataFactory.*;

import com.querydsl.core.types.dsl.*;

import com.querydsl.core.types.PathMetadata;
import javax.annotation.processing.Generated;
import com.querydsl.core.types.Path;


/**
 * QAdminModerationAction is a Querydsl query type for AdminModerationAction
 */
@Generated("com.querydsl.codegen.DefaultEntitySerializer")
public class QAdminModerationAction extends EntityPathBase<AdminModerationAction> {

    private static final long serialVersionUID = 1218579300L;

    public static final QAdminModerationAction adminModerationAction = new QAdminModerationAction("adminModerationAction");

    public final community.config.QAuditingFields _super = new community.config.QAuditingFields(this);

    public final StringPath actionType = createString("actionType");

    public final StringPath actorEmail = createString("actorEmail");

    public final NumberPath<Long> actorMemberId = createNumber("actorMemberId", Long.class);

    //inherited
    public final DateTimePath<java.time.LocalDateTime> createdAt = _super.createdAt;

    public final NumberPath<Long> moderationActionId = createNumber("moderationActionId", Long.class);

    //inherited
    public final DateTimePath<java.time.LocalDateTime> modifiedAt = _super.modifiedAt;

    public final StringPath reason = createString("reason");

    public final NumberPath<Long> targetId = createNumber("targetId", Long.class);

    public final StringPath targetType = createString("targetType");

    public QAdminModerationAction(String variable) {
        super(AdminModerationAction.class, forVariable(variable));
    }

    public QAdminModerationAction(Path<? extends AdminModerationAction> path) {
        super(path.getType(), path.getMetadata());
    }

    public QAdminModerationAction(PathMetadata metadata) {
        super(AdminModerationAction.class, metadata);
    }

}

