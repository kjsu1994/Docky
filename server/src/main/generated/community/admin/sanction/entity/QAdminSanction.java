package community.admin.sanction.entity;

import static com.querydsl.core.types.PathMetadataFactory.*;

import com.querydsl.core.types.dsl.*;

import com.querydsl.core.types.PathMetadata;
import javax.annotation.processing.Generated;
import com.querydsl.core.types.Path;
import com.querydsl.core.types.dsl.PathInits;


/**
 * QAdminSanction is a Querydsl query type for AdminSanction
 */
@Generated("com.querydsl.codegen.DefaultEntitySerializer")
public class QAdminSanction extends EntityPathBase<AdminSanction> {

    private static final long serialVersionUID = 269337902L;

    private static final PathInits INITS = PathInits.DIRECT2;

    public static final QAdminSanction adminSanction = new QAdminSanction("adminSanction");

    public final community.config.QAuditingFields _super = new community.config.QAuditingFields(this);

    //inherited
    public final DateTimePath<java.time.LocalDateTime> createdAt = _super.createdAt;

    public final DateTimePath<java.time.LocalDateTime> endsAt = createDateTime("endsAt", java.time.LocalDateTime.class);

    //inherited
    public final DateTimePath<java.time.LocalDateTime> modifiedAt = _super.modifiedAt;

    public final StringPath reason = createString("reason");

    public final DateTimePath<java.time.LocalDateTime> releasedAt = createDateTime("releasedAt", java.time.LocalDateTime.class);

    public final StringPath releasedByEmail = createString("releasedByEmail");

    public final NumberPath<Long> releasedByMemberId = createNumber("releasedByMemberId", Long.class);

    public final StringPath releaseReason = createString("releaseReason");

    public final NumberPath<Long> sanctionId = createNumber("sanctionId", Long.class);

    public final EnumPath<AdminSanction.SanctionStatus> sanctionStatus = createEnum("sanctionStatus", AdminSanction.SanctionStatus.class);

    public final EnumPath<AdminSanction.SanctionType> sanctionType = createEnum("sanctionType", AdminSanction.SanctionType.class);

    public final DateTimePath<java.time.LocalDateTime> startsAt = createDateTime("startsAt", java.time.LocalDateTime.class);

    public final community.member.entity.QMember targetMember;

    public QAdminSanction(String variable) {
        this(AdminSanction.class, forVariable(variable), INITS);
    }

    public QAdminSanction(Path<? extends AdminSanction> path) {
        this(path.getType(), path.getMetadata(), PathInits.getFor(path.getMetadata(), INITS));
    }

    public QAdminSanction(PathMetadata metadata) {
        this(metadata, PathInits.getFor(metadata, INITS));
    }

    public QAdminSanction(PathMetadata metadata, PathInits inits) {
        this(AdminSanction.class, metadata, inits);
    }

    public QAdminSanction(Class<? extends AdminSanction> type, PathMetadata metadata, PathInits inits) {
        super(type, metadata, inits);
        this.targetMember = inits.isInitialized("targetMember") ? new community.member.entity.QMember(forProperty("targetMember"), inits.get("targetMember")) : null;
    }

}

