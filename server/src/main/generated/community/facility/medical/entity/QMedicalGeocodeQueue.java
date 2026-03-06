package community.facility.medical.entity;

import static com.querydsl.core.types.PathMetadataFactory.*;

import com.querydsl.core.types.dsl.*;

import com.querydsl.core.types.PathMetadata;
import javax.annotation.processing.Generated;
import com.querydsl.core.types.Path;
import com.querydsl.core.types.dsl.PathInits;


/**
 * QMedicalGeocodeQueue is a Querydsl query type for MedicalGeocodeQueue
 */
@Generated("com.querydsl.codegen.DefaultEntitySerializer")
public class QMedicalGeocodeQueue extends EntityPathBase<MedicalGeocodeQueue> {

    private static final long serialVersionUID = 1198024604L;

    private static final PathInits INITS = PathInits.DIRECT2;

    public static final QMedicalGeocodeQueue medicalGeocodeQueue = new QMedicalGeocodeQueue("medicalGeocodeQueue");

    public final community.config.QAuditingFields _super = new community.config.QAuditingFields(this);

    public final NumberPath<Integer> attemptCount = createNumber("attemptCount", Integer.class);

    //inherited
    public final DateTimePath<java.time.LocalDateTime> createdAt = _super.createdAt;

    public final StringPath lastError = createString("lastError");

    public final DateTimePath<java.time.LocalDateTime> lastTriedAt = createDateTime("lastTriedAt", java.time.LocalDateTime.class);

    public final StringPath leasedBy = createString("leasedBy");

    public final DateTimePath<java.time.LocalDateTime> leasedUntil = createDateTime("leasedUntil", java.time.LocalDateTime.class);

    public final NumberPath<Long> medicalGeocodeQueueId = createNumber("medicalGeocodeQueueId", Long.class);

    public final QMedicalLot medicalLot;

    //inherited
    public final DateTimePath<java.time.LocalDateTime> modifiedAt = _super.modifiedAt;

    public final StringPath seedAddress = createString("seedAddress");

    public final StringPath status = createString("status");

    public QMedicalGeocodeQueue(String variable) {
        this(MedicalGeocodeQueue.class, forVariable(variable), INITS);
    }

    public QMedicalGeocodeQueue(Path<? extends MedicalGeocodeQueue> path) {
        this(path.getType(), path.getMetadata(), PathInits.getFor(path.getMetadata(), INITS));
    }

    public QMedicalGeocodeQueue(PathMetadata metadata) {
        this(metadata, PathInits.getFor(metadata, INITS));
    }

    public QMedicalGeocodeQueue(PathMetadata metadata, PathInits inits) {
        this(MedicalGeocodeQueue.class, metadata, inits);
    }

    public QMedicalGeocodeQueue(Class<? extends MedicalGeocodeQueue> type, PathMetadata metadata, PathInits inits) {
        super(type, metadata, inits);
        this.medicalLot = inits.isInitialized("medicalLot") ? new QMedicalLot(forProperty("medicalLot")) : null;
    }

}

