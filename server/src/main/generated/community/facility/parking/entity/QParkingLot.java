package community.facility.parking.entity;

import static com.querydsl.core.types.PathMetadataFactory.*;

import com.querydsl.core.types.dsl.*;

import com.querydsl.core.types.PathMetadata;
import javax.annotation.processing.Generated;
import com.querydsl.core.types.Path;


/**
 * QParkingLot is a Querydsl query type for ParkingLot
 */
@Generated("com.querydsl.codegen.DefaultEntitySerializer")
public class QParkingLot extends EntityPathBase<ParkingLot> {

    private static final long serialVersionUID = -734221464L;

    public static final QParkingLot parkingLot = new QParkingLot("parkingLot");

    public final community.config.QAuditingFields _super = new community.config.QAuditingFields(this);

    public final StringPath accessibleYn = createString("accessibleYn");

    public final NumberPath<Integer> baseFee = createNumber("baseFee", Integer.class);

    public final NumberPath<Integer> baseTimeMinutes = createNumber("baseTimeMinutes", Integer.class);

    //inherited
    public final DateTimePath<java.time.LocalDateTime> createdAt = _super.createdAt;

    public final DatePath<java.time.LocalDate> dataBaseDate = createDate("dataBaseDate", java.time.LocalDate.class);

    public final NumberPath<Integer> dayTicketFee = createNumber("dayTicketFee", Integer.class);

    public final NumberPath<Integer> dayTicketTimeMinutes = createNumber("dayTicketTimeMinutes", Integer.class);

    public final NumberPath<Integer> extraFee = createNumber("extraFee", Integer.class);

    public final NumberPath<Integer> extraTimeMinutes = createNumber("extraTimeMinutes", Integer.class);

    public final StringPath feeInfo = createString("feeInfo");

    public final StringPath holidayEnd = createString("holidayEnd");

    public final StringPath holidayStart = createString("holidayStart");

    public final NumberPath<Double> latitude = createNumber("latitude", Double.class);

    public final NumberPath<Double> longitude = createNumber("longitude", Double.class);

    public final StringPath lotAddress = createString("lotAddress");

    public final StringPath managementNo = createString("managementNo");

    //inherited
    public final DateTimePath<java.time.LocalDateTime> modifiedAt = _super.modifiedAt;

    public final NumberPath<Integer> monthlyFee = createNumber("monthlyFee", Integer.class);

    public final StringPath operationDays = createString("operationDays");

    public final StringPath parkingCategory = createString("parkingCategory");

    public final NumberPath<Long> parkingLotId = createNumber("parkingLotId", Long.class);

    public final StringPath parkingName = createString("parkingName");

    public final NumberPath<Integer> parkingSpaces = createNumber("parkingSpaces", Integer.class);

    public final StringPath parkingType = createString("parkingType");

    public final StringPath paymentMethod = createString("paymentMethod");

    public final StringPath phoneNumber = createString("phoneNumber");

    public final StringPath providerCode = createString("providerCode");

    public final StringPath providerName = createString("providerName");

    public final StringPath roadAddress = createString("roadAddress");

    public final StringPath saturdayEnd = createString("saturdayEnd");

    public final StringPath saturdayStart = createString("saturdayStart");

    public final StringPath weekdayEnd = createString("weekdayEnd");

    public final StringPath weekdayStart = createString("weekdayStart");

    public QParkingLot(String variable) {
        super(ParkingLot.class, forVariable(variable));
    }

    public QParkingLot(Path<? extends ParkingLot> path) {
        super(path.getType(), path.getMetadata());
    }

    public QParkingLot(PathMetadata metadata) {
        super(ParkingLot.class, metadata);
    }

}

