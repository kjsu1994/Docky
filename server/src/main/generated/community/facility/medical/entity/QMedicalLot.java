package community.facility.medical.entity;

import static com.querydsl.core.types.PathMetadataFactory.*;

import com.querydsl.core.types.dsl.*;

import com.querydsl.core.types.PathMetadata;
import javax.annotation.processing.Generated;
import com.querydsl.core.types.Path;


/**
 * QMedicalLot is a Querydsl query type for MedicalLot
 */
@Generated("com.querydsl.codegen.DefaultEntitySerializer")
public class QMedicalLot extends EntityPathBase<MedicalLot> {

    private static final long serialVersionUID = 1654451336L;

    public static final QMedicalLot medicalLot = new QMedicalLot("medicalLot");

    public final community.config.QAuditingFields _super = new community.config.QAuditingFields(this);

    //inherited
    public final DateTimePath<java.time.LocalDateTime> createdAt = _super.createdAt;

    public final StringPath departmentName = createString("departmentName");

    public final NumberPath<Integer> equipmentTypeCount = createNumber("equipmentTypeCount", Integer.class);

    public final StringPath institutionCode = createString("institutionCode");

    public final StringPath institutionName = createString("institutionName");

    public final StringPath institutionType = createString("institutionType");

    public final NumberPath<Double> latitude = createNumber("latitude", Double.class);

    public final NumberPath<Double> longitude = createNumber("longitude", Double.class);

    public final NumberPath<Long> medicalLotId = createNumber("medicalLotId", Long.class);

    public final NumberPath<Integer> modelCount = createNumber("modelCount", Integer.class);

    //inherited
    public final DateTimePath<java.time.LocalDateTime> modifiedAt = _super.modifiedAt;

    public final DatePath<java.time.LocalDate> openedAt = createDate("openedAt", java.time.LocalDate.class);

    public final StringPath primaryEquipmentCategory = createString("primaryEquipmentCategory");

    public final StringPath primaryEquipmentCategoryCode = createString("primaryEquipmentCategoryCode");

    public final StringPath regionAddress = createString("regionAddress");

    public final StringPath roadAddress = createString("roadAddress");

    public final StringPath sidoName = createString("sidoName");

    public final StringPath sigunguName = createString("sigunguName");

    public final NumberPath<Integer> totalEquipmentCount = createNumber("totalEquipmentCount", Integer.class);

    public QMedicalLot(String variable) {
        super(MedicalLot.class, forVariable(variable));
    }

    public QMedicalLot(Path<? extends MedicalLot> path) {
        super(path.getType(), path.getMetadata());
    }

    public QMedicalLot(PathMetadata metadata) {
        super(MedicalLot.class, metadata);
    }

}

