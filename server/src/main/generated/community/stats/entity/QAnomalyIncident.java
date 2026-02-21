package community.stats.entity;

import static com.querydsl.core.types.PathMetadataFactory.*;

import com.querydsl.core.types.dsl.*;

import com.querydsl.core.types.PathMetadata;
import javax.annotation.processing.Generated;
import com.querydsl.core.types.Path;


/**
 * QAnomalyIncident is a Querydsl query type for AnomalyIncident
 */
@Generated("com.querydsl.codegen.DefaultEntitySerializer")
public class QAnomalyIncident extends EntityPathBase<AnomalyIncident> {

    private static final long serialVersionUID = 2124644062L;

    public static final QAnomalyIncident anomalyIncident = new QAnomalyIncident("anomalyIncident");

    public final community.config.QAuditingFields _super = new community.config.QAuditingFields(this);

    public final StringPath actionTaken = createString("actionTaken");

    public final StringPath actorId = createString("actorId");

    public final StringPath assignee = createString("assignee");

    //inherited
    public final DateTimePath<java.time.LocalDateTime> createdAt = _super.createdAt;

    public final NumberPath<Long> eventCount = createNumber("eventCount", Long.class);

    public final NumberPath<Long> hardLimitPerMinute = createNumber("hardLimitPerMinute", Long.class);

    public final NumberPath<Long> incidentId = createNumber("incidentId", Long.class);

    public final EnumPath<AnomalyIncident.IncidentStatus> incidentStatus = createEnum("incidentStatus", AnomalyIncident.IncidentStatus.class);

    public final BooleanPath limitExceeded = createBoolean("limitExceeded");

    public final StringPath metric = createString("metric");

    //inherited
    public final DateTimePath<java.time.LocalDateTime> modifiedAt = _super.modifiedAt;

    public final StringPath note = createString("note");

    public final DateTimePath<java.time.LocalDateTime> resolvedAt = createDateTime("resolvedAt", java.time.LocalDateTime.class);

    public final NumberPath<Double> zScore = createNumber("zScore", Double.class);

    public final BooleanPath zScoreExceeded = createBoolean("zScoreExceeded");

    public QAnomalyIncident(String variable) {
        super(AnomalyIncident.class, forVariable(variable));
    }

    public QAnomalyIncident(Path<? extends AnomalyIncident> path) {
        super(path.getType(), path.getMetadata());
    }

    public QAnomalyIncident(PathMetadata metadata) {
        super(AnomalyIncident.class, metadata);
    }

}

