package community.admin.notification.entity;

import static com.querydsl.core.types.PathMetadataFactory.*;

import com.querydsl.core.types.dsl.*;

import com.querydsl.core.types.PathMetadata;
import javax.annotation.processing.Generated;
import com.querydsl.core.types.Path;


/**
 * QAdminNotification is a Querydsl query type for AdminNotification
 */
@Generated("com.querydsl.codegen.DefaultEntitySerializer")
public class QAdminNotification extends EntityPathBase<AdminNotification> {

    private static final long serialVersionUID = 643533358L;

    public static final QAdminNotification adminNotification = new QAdminNotification("adminNotification");

    public final community.config.QAuditingFields _super = new community.config.QAuditingFields(this);

    //inherited
    public final DateTimePath<java.time.LocalDateTime> createdAt = _super.createdAt;

    public final StringPath linkUrl = createString("linkUrl");

    public final StringPath message = createString("message");

    //inherited
    public final DateTimePath<java.time.LocalDateTime> modifiedAt = _super.modifiedAt;

    public final NumberPath<Long> notificationId = createNumber("notificationId", Long.class);

    public final StringPath notificationType = createString("notificationType");

    public final StringPath payloadJson = createString("payloadJson");

    public final BooleanPath readYn = createBoolean("readYn");

    public final StringPath severity = createString("severity");

    public final StringPath title = createString("title");

    public QAdminNotification(String variable) {
        super(AdminNotification.class, forVariable(variable));
    }

    public QAdminNotification(Path<? extends AdminNotification> path) {
        super(path.getType(), path.getMetadata());
    }

    public QAdminNotification(PathMetadata metadata) {
        super(AdminNotification.class, metadata);
    }

}

