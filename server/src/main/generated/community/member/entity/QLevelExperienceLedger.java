package community.member.entity;

import static com.querydsl.core.types.PathMetadataFactory.*;

import com.querydsl.core.types.dsl.*;

import com.querydsl.core.types.PathMetadata;
import javax.annotation.processing.Generated;
import com.querydsl.core.types.Path;
import com.querydsl.core.types.dsl.PathInits;


/**
 * QLevelExperienceLedger is a Querydsl query type for LevelExperienceLedger
 */
@Generated("com.querydsl.codegen.DefaultEntitySerializer")
public class QLevelExperienceLedger extends EntityPathBase<LevelExperienceLedger> {

    private static final long serialVersionUID = -1212168581L;

    private static final PathInits INITS = PathInits.DIRECT2;

    public static final QLevelExperienceLedger levelExperienceLedger = new QLevelExperienceLedger("levelExperienceLedger");

    public final community.config.QAuditingFields _super = new community.config.QAuditingFields(this);

    public final NumberPath<Integer> baseExp = createNumber("baseExp", Integer.class);

    //inherited
    public final DateTimePath<java.time.LocalDateTime> createdAt = _super.createdAt;

    public final StringPath eventKey = createString("eventKey");

    public final EnumPath<LevelExperienceLedger.ExperienceEventType> eventType = createEnum("eventType", LevelExperienceLedger.ExperienceEventType.class);

    public final NumberPath<Integer> grantedExp = createNumber("grantedExp", Integer.class);

    public final NumberPath<Long> ledgerId = createNumber("ledgerId", Long.class);

    public final QMember member;

    //inherited
    public final DateTimePath<java.time.LocalDateTime> modifiedAt = _super.modifiedAt;

    public final NumberPath<Integer> penaltyExp = createNumber("penaltyExp", Integer.class);

    public final StringPath reason = createString("reason");

    public final StringPath referenceId = createString("referenceId");

    public final StringPath referenceType = createString("referenceType");

    public final StringPath sourceIp = createString("sourceIp");

    public QLevelExperienceLedger(String variable) {
        this(LevelExperienceLedger.class, forVariable(variable), INITS);
    }

    public QLevelExperienceLedger(Path<? extends LevelExperienceLedger> path) {
        this(path.getType(), path.getMetadata(), PathInits.getFor(path.getMetadata(), INITS));
    }

    public QLevelExperienceLedger(PathMetadata metadata) {
        this(metadata, PathInits.getFor(metadata, INITS));
    }

    public QLevelExperienceLedger(PathMetadata metadata, PathInits inits) {
        this(LevelExperienceLedger.class, metadata, inits);
    }

    public QLevelExperienceLedger(Class<? extends LevelExperienceLedger> type, PathMetadata metadata, PathInits inits) {
        super(type, metadata, inits);
        this.member = inits.isInitialized("member") ? new QMember(forProperty("member"), inits.get("member")) : null;
    }

}

