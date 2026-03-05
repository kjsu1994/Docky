package community.facility.medical.entity;

import static com.querydsl.core.types.PathMetadataFactory.*;

import com.querydsl.core.types.dsl.*;

import com.querydsl.core.types.PathMetadata;
import javax.annotation.processing.Generated;
import com.querydsl.core.types.Path;
import com.querydsl.core.types.dsl.PathInits;


/**
 * QMedicalEquipment is a Querydsl query type for MedicalEquipment
 */
@Generated("com.querydsl.codegen.DefaultEntitySerializer")
public class QMedicalEquipment extends EntityPathBase<MedicalEquipment> {

    private static final long serialVersionUID = 115288453L;

    private static final PathInits INITS = PathInits.DIRECT2;

    public static final QMedicalEquipment medicalEquipment = new QMedicalEquipment("medicalEquipment");

    public final community.config.QAuditingFields _super = new community.config.QAuditingFields(this);

    //inherited
    public final DateTimePath<java.time.LocalDateTime> createdAt = _super.createdAt;

    public final StringPath equipmentCategoryCode = createString("equipmentCategoryCode");

    public final StringPath equipmentCategoryName = createString("equipmentCategoryName");

    public final NumberPath<Integer> equipmentCount = createNumber("equipmentCount", Integer.class);

    public final StringPath equipmentTypeCode = createString("equipmentTypeCode");

    public final StringPath equipmentTypeName = createString("equipmentTypeName");

    public final StringPath institutionCode = createString("institutionCode");

    public final NumberPath<Long> medicalEquipmentId = createNumber("medicalEquipmentId", Long.class);

    public final QMedicalLot medicalLot;

    public final StringPath modelName = createString("modelName");

    //inherited
    public final DateTimePath<java.time.LocalDateTime> modifiedAt = _super.modifiedAt;

    public final StringPath permitNo = createString("permitNo");

    public QMedicalEquipment(String variable) {
        this(MedicalEquipment.class, forVariable(variable), INITS);
    }

    public QMedicalEquipment(Path<? extends MedicalEquipment> path) {
        this(path.getType(), path.getMetadata(), PathInits.getFor(path.getMetadata(), INITS));
    }

    public QMedicalEquipment(PathMetadata metadata) {
        this(metadata, PathInits.getFor(metadata, INITS));
    }

    public QMedicalEquipment(PathMetadata metadata, PathInits inits) {
        this(MedicalEquipment.class, metadata, inits);
    }

    public QMedicalEquipment(Class<? extends MedicalEquipment> type, PathMetadata metadata, PathInits inits) {
        super(type, metadata, inits);
        this.medicalLot = inits.isInitialized("medicalLot") ? new QMedicalLot(forProperty("medicalLot")) : null;
    }

}

