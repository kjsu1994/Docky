package community.facility.bunker.entity;

import static com.querydsl.core.types.PathMetadataFactory.*;

import com.querydsl.core.types.dsl.*;

import com.querydsl.core.types.PathMetadata;
import javax.annotation.processing.Generated;
import com.querydsl.core.types.Path;


/**
 * QBunkerLot is a Querydsl query type for BunkerLot
 */
@Generated("com.querydsl.codegen.DefaultEntitySerializer")
public class QBunkerLot extends EntityPathBase<BunkerLot> {

    private static final long serialVersionUID = 1281796756L;

    public static final QBunkerLot bunkerLot = new QBunkerLot("bunkerLot");

    public final community.config.QAuditingFields _super = new community.config.QAuditingFields(this);

    public final NumberPath<Long> bunkerLotId = createNumber("bunkerLotId", Long.class);

    public final NumberPath<Double> coordinateX = createNumber("coordinateX", Double.class);

    public final NumberPath<Double> coordinateY = createNumber("coordinateY", Double.class);

    //inherited
    public final DateTimePath<java.time.LocalDateTime> createdAt = _super.createdAt;

    public final StringPath dataUpdatedAt = createString("dataUpdatedAt");

    public final StringPath dataUpdateType = createString("dataUpdateType");

    public final DatePath<java.time.LocalDate> designationDate = createDate("designationDate", java.time.LocalDate.class);

    public final NumberPath<Double> facilityAreaSquareMeter = createNumber("facilityAreaSquareMeter", Double.class);

    public final StringPath facilityCategory = createString("facilityCategory");

    public final StringPath facilityLocation = createString("facilityLocation");

    public final StringPath facilityName = createString("facilityName");

    public final StringPath fullAddress = createString("fullAddress");

    public final StringPath lastModifiedAt = createString("lastModifiedAt");

    public final NumberPath<Double> latitude = createNumber("latitude", Double.class);

    public final StringPath localGovCode = createString("localGovCode");

    public final NumberPath<Double> longitude = createNumber("longitude", Double.class);

    public final StringPath managementNo = createString("managementNo");

    public final NumberPath<Integer> maxCapacity = createNumber("maxCapacity", Integer.class);

    //inherited
    public final DateTimePath<java.time.LocalDateTime> modifiedAt = _super.modifiedAt;

    public final StringPath operationStatus = createString("operationStatus");

    public final DatePath<java.time.LocalDate> releaseDate = createDate("releaseDate", java.time.LocalDate.class);

    public final StringPath roadAddress = createString("roadAddress");

    public final StringPath roadZipCode = createString("roadZipCode");

    public QBunkerLot(String variable) {
        super(BunkerLot.class, forVariable(variable));
    }

    public QBunkerLot(Path<? extends BunkerLot> path) {
        super(path.getType(), path.getMetadata());
    }

    public QBunkerLot(PathMetadata metadata) {
        super(BunkerLot.class, metadata);
    }

}

