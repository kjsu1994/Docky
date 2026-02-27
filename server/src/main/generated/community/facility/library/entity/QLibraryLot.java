package community.facility.library.entity;

import static com.querydsl.core.types.PathMetadataFactory.*;

import com.querydsl.core.types.dsl.*;

import com.querydsl.core.types.PathMetadata;
import javax.annotation.processing.Generated;
import com.querydsl.core.types.Path;


/**
 * QLibraryLot is a Querydsl query type for LibraryLot
 */
@Generated("com.querydsl.codegen.DefaultEntitySerializer")
public class QLibraryLot extends EntityPathBase<LibraryLot> {

    private static final long serialVersionUID = 362892744L;

    public static final QLibraryLot libraryLot = new QLibraryLot("libraryLot");

    public final community.config.QAuditingFields _super = new community.config.QAuditingFields(this);

    public final NumberPath<Integer> bookCount = createNumber("bookCount", Integer.class);

    public final NumberPath<Double> buildingArea = createNumber("buildingArea", Double.class);

    public final StringPath closedDay = createString("closedDay");

    //inherited
    public final DateTimePath<java.time.LocalDateTime> createdAt = _super.createdAt;

    public final DatePath<java.time.LocalDate> dataBaseDate = createDate("dataBaseDate", java.time.LocalDate.class);

    public final StringPath holidayEnd = createString("holidayEnd");

    public final StringPath holidayStart = createString("holidayStart");

    public final StringPath homepageUrl = createString("homepageUrl");

    public final NumberPath<Double> latitude = createNumber("latitude", Double.class);

    public final NumberPath<Integer> lendableCount = createNumber("lendableCount", Integer.class);

    public final NumberPath<Integer> lendableDays = createNumber("lendableDays", Integer.class);

    public final NumberPath<Long> libraryLotId = createNumber("libraryLotId", Long.class);

    public final StringPath libraryName = createString("libraryName");

    public final StringPath libraryType = createString("libraryType");

    public final NumberPath<Double> longitude = createNumber("longitude", Double.class);

    //inherited
    public final DateTimePath<java.time.LocalDateTime> modifiedAt = _super.modifiedAt;

    public final NumberPath<Integer> nonBookCount = createNumber("nonBookCount", Integer.class);

    public final StringPath operatorName = createString("operatorName");

    public final StringPath phoneNumber = createString("phoneNumber");

    public final StringPath providerCode = createString("providerCode");

    public final StringPath providerName = createString("providerName");

    public final NumberPath<Integer> readingSeatCount = createNumber("readingSeatCount", Integer.class);

    public final StringPath roadAddress = createString("roadAddress");

    public final StringPath saturdayEnd = createString("saturdayEnd");

    public final StringPath saturdayStart = createString("saturdayStart");

    public final NumberPath<Integer> serialCount = createNumber("serialCount", Integer.class);

    public final StringPath sidoName = createString("sidoName");

    public final StringPath sigunguName = createString("sigunguName");

    public final NumberPath<Double> siteArea = createNumber("siteArea", Double.class);

    public final StringPath weekdayEnd = createString("weekdayEnd");

    public final StringPath weekdayStart = createString("weekdayStart");

    public QLibraryLot(String variable) {
        super(LibraryLot.class, forVariable(variable));
    }

    public QLibraryLot(Path<? extends LibraryLot> path) {
        super(path.getType(), path.getMetadata());
    }

    public QLibraryLot(PathMetadata metadata) {
        super(LibraryLot.class, metadata);
    }

}

