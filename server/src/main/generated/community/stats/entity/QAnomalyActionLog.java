package community.stats.entity;

import static com.querydsl.core.types.PathMetadataFactory.*;

import com.querydsl.core.types.dsl.*;

import com.querydsl.core.types.PathMetadata;
import javax.annotation.processing.Generated;
import com.querydsl.core.types.Path;
import com.querydsl.core.types.dsl.PathInits;


/**
 * QAnomalyActionLog is a Querydsl query type for AnomalyActionLog
 */
@Generated("com.querydsl.codegen.DefaultEntitySerializer")
public class QAnomalyActionLog extends EntityPathBase<AnomalyActionLog> {

    private static final long serialVersionUID = -1058766686L;

    private static final PathInits INITS = PathInits.DIRECT2;

    public static final QAnomalyActionLog anomalyActionLog = new QAnomalyActionLog("anomalyActionLog");

    public final NumberPath<Long> actionLogId = createNumber("actionLogId", Long.class);

    public final StringPath actionType = createString("actionType");

    public final StringPath actor = createString("actor");

    public final DateTimePath<java.time.LocalDateTime> createdAt = createDateTime("createdAt", java.time.LocalDateTime.class);

    public final StringPath description = createString("description");

    public final QAnomalyIncident incident;

    public QAnomalyActionLog(String variable) {
        this(AnomalyActionLog.class, forVariable(variable), INITS);
    }

    public QAnomalyActionLog(Path<? extends AnomalyActionLog> path) {
        this(path.getType(), path.getMetadata(), PathInits.getFor(path.getMetadata(), INITS));
    }

    public QAnomalyActionLog(PathMetadata metadata) {
        this(metadata, PathInits.getFor(metadata, INITS));
    }

    public QAnomalyActionLog(PathMetadata metadata, PathInits inits) {
        this(AnomalyActionLog.class, metadata, inits);
    }

    public QAnomalyActionLog(Class<? extends AnomalyActionLog> type, PathMetadata metadata, PathInits inits) {
        super(type, metadata, inits);
        this.incident = inits.isInitialized("incident") ? new QAnomalyIncident(forProperty("incident")) : null;
    }

}

