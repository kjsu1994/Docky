package community.admin.banner.entity;

import static com.querydsl.core.types.PathMetadataFactory.*;

import com.querydsl.core.types.dsl.*;

import com.querydsl.core.types.PathMetadata;
import javax.annotation.processing.Generated;
import com.querydsl.core.types.Path;


/**
 * QAdminBannerEvent is a Querydsl query type for AdminBannerEvent
 */
@Generated("com.querydsl.codegen.DefaultEntitySerializer")
public class QAdminBannerEvent extends EntityPathBase<AdminBannerEvent> {

    private static final long serialVersionUID = -1909586068L;

    public static final QAdminBannerEvent adminBannerEvent = new QAdminBannerEvent("adminBannerEvent");

    public final community.config.QAuditingFields _super = new community.config.QAuditingFields(this);

    public final NumberPath<Long> bannerEventId = createNumber("bannerEventId", Long.class);

    public final NumberPath<Long> bannerId = createNumber("bannerId", Long.class);

    public final StringPath clientIp = createString("clientIp");

    //inherited
    public final DateTimePath<java.time.LocalDateTime> createdAt = _super.createdAt;

    public final EnumPath<AdminBannerEvent.EventType> eventType = createEnum("eventType", AdminBannerEvent.EventType.class);

    public final StringPath memberEmail = createString("memberEmail");

    public final NumberPath<Long> memberId = createNumber("memberId", Long.class);

    //inherited
    public final DateTimePath<java.time.LocalDateTime> modifiedAt = _super.modifiedAt;

    public final StringPath placement = createString("placement");

    public final StringPath userAgent = createString("userAgent");

    public QAdminBannerEvent(String variable) {
        super(AdminBannerEvent.class, forVariable(variable));
    }

    public QAdminBannerEvent(Path<? extends AdminBannerEvent> path) {
        super(path.getType(), path.getMetadata());
    }

    public QAdminBannerEvent(PathMetadata metadata) {
        super(AdminBannerEvent.class, metadata);
    }

}

