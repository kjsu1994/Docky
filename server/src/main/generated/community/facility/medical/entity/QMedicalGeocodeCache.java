package community.facility.medical.entity;

import static com.querydsl.core.types.PathMetadataFactory.*;

import com.querydsl.core.types.dsl.*;

import com.querydsl.core.types.PathMetadata;
import javax.annotation.processing.Generated;
import com.querydsl.core.types.Path;


/**
 * QMedicalGeocodeCache is a Querydsl query type for MedicalGeocodeCache
 */
@Generated("com.querydsl.codegen.DefaultEntitySerializer")
public class QMedicalGeocodeCache extends EntityPathBase<MedicalGeocodeCache> {

    private static final long serialVersionUID = 1184497165L;

    public static final QMedicalGeocodeCache medicalGeocodeCache = new QMedicalGeocodeCache("medicalGeocodeCache");

    public final community.config.QAuditingFields _super = new community.config.QAuditingFields(this);

    public final StringPath addressHash = createString("addressHash");

    public final NumberPath<Integer> attemptCount = createNumber("attemptCount", Integer.class);

    //inherited
    public final DateTimePath<java.time.LocalDateTime> createdAt = _super.createdAt;

    public final StringPath lastError = createString("lastError");

    public final DateTimePath<java.time.LocalDateTime> lastTriedAt = createDateTime("lastTriedAt", java.time.LocalDateTime.class);

    public final NumberPath<Double> latitude = createNumber("latitude", Double.class);

    public final NumberPath<Double> longitude = createNumber("longitude", Double.class);

    public final NumberPath<Long> medicalGeocodeCacheId = createNumber("medicalGeocodeCacheId", Long.class);

    //inherited
    public final DateTimePath<java.time.LocalDateTime> modifiedAt = _super.modifiedAt;

    public final StringPath normalizedAddress = createString("normalizedAddress");

    public final StringPath status = createString("status");

    public QMedicalGeocodeCache(String variable) {
        super(MedicalGeocodeCache.class, forVariable(variable));
    }

    public QMedicalGeocodeCache(Path<? extends MedicalGeocodeCache> path) {
        super(path.getType(), path.getMetadata());
    }

    public QMedicalGeocodeCache(PathMetadata metadata) {
        super(MedicalGeocodeCache.class, metadata);
    }

}

