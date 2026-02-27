package community.facility.restroom.entity;

import static com.querydsl.core.types.PathMetadataFactory.*;

import com.querydsl.core.types.dsl.*;

import com.querydsl.core.types.PathMetadata;
import javax.annotation.processing.Generated;
import com.querydsl.core.types.Path;


/**
 * QRestroomLot is a Querydsl query type for RestroomLot
 */
@Generated("com.querydsl.codegen.DefaultEntitySerializer")
public class QRestroomLot extends EntityPathBase<RestroomLot> {

    private static final long serialVersionUID = 1045771312L;

    public static final QRestroomLot restroomLot = new QRestroomLot("restroomLot");

    public final community.config.QAuditingFields _super = new community.config.QAuditingFields(this);

    //inherited
    public final DateTimePath<java.time.LocalDateTime> createdAt = _super.createdAt;

    public final DatePath<java.time.LocalDate> dataBaseDate = createDate("dataBaseDate", java.time.LocalDate.class);

    public final StringPath diaperChangeYn = createString("diaperChangeYn");

    public final StringPath emergencyBellYn = createString("emergencyBellYn");

    public final StringPath entranceCctvYn = createString("entranceCctvYn");

    public final NumberPath<Integer> femaleDisabledToiletCount = createNumber("femaleDisabledToiletCount", Integer.class);

    public final NumberPath<Integer> femaleToiletCount = createNumber("femaleToiletCount", Integer.class);

    public final NumberPath<Double> latitude = createNumber("latitude", Double.class);

    public final NumberPath<Double> longitude = createNumber("longitude", Double.class);

    public final StringPath lotAddress = createString("lotAddress");

    public final NumberPath<Integer> maleDisabledToiletCount = createNumber("maleDisabledToiletCount", Integer.class);

    public final NumberPath<Integer> maleToiletCount = createNumber("maleToiletCount", Integer.class);

    public final NumberPath<Integer> maleUrinalCount = createNumber("maleUrinalCount", Integer.class);

    public final StringPath managementNo = createString("managementNo");

    public final StringPath managerName = createString("managerName");

    //inherited
    public final DateTimePath<java.time.LocalDateTime> modifiedAt = _super.modifiedAt;

    public final StringPath openingTime = createString("openingTime");

    public final StringPath openingTimeDetail = createString("openingTimeDetail");

    public final StringPath ownershipType = createString("ownershipType");

    public final StringPath phoneNumber = createString("phoneNumber");

    public final NumberPath<Long> restroomLotId = createNumber("restroomLotId", Long.class);

    public final StringPath restroomName = createString("restroomName");

    public final StringPath restroomType = createString("restroomType");

    public final StringPath roadAddress = createString("roadAddress");

    public QRestroomLot(String variable) {
        super(RestroomLot.class, forVariable(variable));
    }

    public QRestroomLot(Path<? extends RestroomLot> path) {
        super(path.getType(), path.getMetadata());
    }

    public QRestroomLot(PathMetadata metadata) {
        super(RestroomLot.class, metadata);
    }

}

