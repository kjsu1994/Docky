package community.admin.banner.entity;

import static com.querydsl.core.types.PathMetadataFactory.*;

import com.querydsl.core.types.dsl.*;

import com.querydsl.core.types.PathMetadata;
import javax.annotation.processing.Generated;
import com.querydsl.core.types.Path;


/**
 * QAdminBanner is a Querydsl query type for AdminBanner
 */
@Generated("com.querydsl.codegen.DefaultEntitySerializer")
public class QAdminBanner extends EntityPathBase<AdminBanner> {

    private static final long serialVersionUID = 852405198L;

    public static final QAdminBanner adminBanner = new QAdminBanner("adminBanner");

    public final community.config.QAuditingFields _super = new community.config.QAuditingFields(this);

    public final BooleanPath activeYn = createBoolean("activeYn");

    public final StringPath adProvider = createString("adProvider");

    public final StringPath adsenseClient = createString("adsenseClient");

    public final StringPath adsenseSlot = createString("adsenseSlot");

    public final NumberPath<Long> bannerId = createNumber("bannerId", Long.class);

    public final EnumPath<AdminBanner.BannerType> bannerType = createEnum("bannerType", AdminBanner.BannerType.class);

    //inherited
    public final DateTimePath<java.time.LocalDateTime> createdAt = _super.createdAt;

    public final StringPath ctaText = createString("ctaText");

    public final StringPath description = createString("description");

    public final DateTimePath<java.time.LocalDateTime> endAt = createDateTime("endAt", java.time.LocalDateTime.class);

    public final StringPath imageUrl = createString("imageUrl");

    public final StringPath linkUrl = createString("linkUrl");

    //inherited
    public final DateTimePath<java.time.LocalDateTime> modifiedAt = _super.modifiedAt;

    public final EnumPath<AdminBanner.Placement> placement = createEnum("placement", AdminBanner.Placement.class);

    public final NumberPath<Integer> priority = createNumber("priority", Integer.class);

    public final EnumPath<AdminBanner.RenderMode> renderMode = createEnum("renderMode", AdminBanner.RenderMode.class);

    public final DateTimePath<java.time.LocalDateTime> startAt = createDateTime("startAt", java.time.LocalDateTime.class);

    public final EnumPath<AdminBanner.TargetAudience> targetAudience = createEnum("targetAudience", AdminBanner.TargetAudience.class);

    public final StringPath title = createString("title");

    public QAdminBanner(String variable) {
        super(AdminBanner.class, forVariable(variable));
    }

    public QAdminBanner(Path<? extends AdminBanner> path) {
        super(path.getType(), path.getMetadata());
    }

    public QAdminBanner(PathMetadata metadata) {
        super(AdminBanner.class, metadata);
    }

}

