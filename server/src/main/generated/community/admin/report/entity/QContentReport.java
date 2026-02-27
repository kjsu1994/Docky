package community.admin.report.entity;

import static com.querydsl.core.types.PathMetadataFactory.*;

import com.querydsl.core.types.dsl.*;

import com.querydsl.core.types.PathMetadata;
import javax.annotation.processing.Generated;
import com.querydsl.core.types.Path;
import com.querydsl.core.types.dsl.PathInits;


/**
 * QContentReport is a Querydsl query type for ContentReport
 */
@Generated("com.querydsl.codegen.DefaultEntitySerializer")
public class QContentReport extends EntityPathBase<ContentReport> {

    private static final long serialVersionUID = -753854024L;

    private static final PathInits INITS = PathInits.DIRECT2;

    public static final QContentReport contentReport = new QContentReport("contentReport");

    public final community.config.QAuditingFields _super = new community.config.QAuditingFields(this);

    public final StringPath adminNote = createString("adminNote");

    //inherited
    public final DateTimePath<java.time.LocalDateTime> createdAt = _super.createdAt;

    public final StringPath detail = createString("detail");

    public final DateTimePath<java.time.LocalDateTime> handledAt = createDateTime("handledAt", java.time.LocalDateTime.class);

    public final StringPath handledBy = createString("handledBy");

    //inherited
    public final DateTimePath<java.time.LocalDateTime> modifiedAt = _super.modifiedAt;

    public final StringPath reason = createString("reason");

    public final community.member.entity.QMember reporter;

    public final NumberPath<Long> reportId = createNumber("reportId", Long.class);

    public final EnumPath<ContentReport.ReportStatus> reportStatus = createEnum("reportStatus", ContentReport.ReportStatus.class);

    public final NumberPath<Long> targetId = createNumber("targetId", Long.class);

    public final EnumPath<ContentReport.ReportTargetType> targetType = createEnum("targetType", ContentReport.ReportTargetType.class);

    public QContentReport(String variable) {
        this(ContentReport.class, forVariable(variable), INITS);
    }

    public QContentReport(Path<? extends ContentReport> path) {
        this(path.getType(), path.getMetadata(), PathInits.getFor(path.getMetadata(), INITS));
    }

    public QContentReport(PathMetadata metadata) {
        this(metadata, PathInits.getFor(metadata, INITS));
    }

    public QContentReport(PathMetadata metadata, PathInits inits) {
        this(ContentReport.class, metadata, inits);
    }

    public QContentReport(Class<? extends ContentReport> type, PathMetadata metadata, PathInits inits) {
        super(type, metadata, inits);
        this.reporter = inits.isInitialized("reporter") ? new community.member.entity.QMember(forProperty("reporter"), inits.get("reporter")) : null;
    }

}

