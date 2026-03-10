package community.game.lasvegas.entity;

import static com.querydsl.core.types.PathMetadataFactory.*;

import com.querydsl.core.types.dsl.*;

import com.querydsl.core.types.PathMetadata;
import javax.annotation.processing.Generated;
import com.querydsl.core.types.Path;
import com.querydsl.core.types.dsl.PathInits;


/**
 * QLasVegasRoomMember is a Querydsl query type for LasVegasRoomMember
 */
@Generated("com.querydsl.codegen.DefaultEntitySerializer")
public class QLasVegasRoomMember extends EntityPathBase<LasVegasRoomMember> {

    private static final long serialVersionUID = 361902401L;

    private static final PathInits INITS = PathInits.DIRECT2;

    public static final QLasVegasRoomMember lasVegasRoomMember = new QLasVegasRoomMember("lasVegasRoomMember");

    public final community.config.QAuditingFields _super = new community.config.QAuditingFields(this);

    //inherited
    public final DateTimePath<java.time.LocalDateTime> createdAt = _super.createdAt;

    public final NumberPath<Long> lasVegasRoomMemberId = createNumber("lasVegasRoomMemberId", Long.class);

    public final community.member.entity.QMember member;

    //inherited
    public final DateTimePath<java.time.LocalDateTime> modifiedAt = _super.modifiedAt;

    public final BooleanPath ready = createBoolean("ready");

    public final QLasVegasRoom room;

    public final NumberPath<Integer> seatNo = createNumber("seatNo", Integer.class);

    public QLasVegasRoomMember(String variable) {
        this(LasVegasRoomMember.class, forVariable(variable), INITS);
    }

    public QLasVegasRoomMember(Path<? extends LasVegasRoomMember> path) {
        this(path.getType(), path.getMetadata(), PathInits.getFor(path.getMetadata(), INITS));
    }

    public QLasVegasRoomMember(PathMetadata metadata) {
        this(metadata, PathInits.getFor(metadata, INITS));
    }

    public QLasVegasRoomMember(PathMetadata metadata, PathInits inits) {
        this(LasVegasRoomMember.class, metadata, inits);
    }

    public QLasVegasRoomMember(Class<? extends LasVegasRoomMember> type, PathMetadata metadata, PathInits inits) {
        super(type, metadata, inits);
        this.member = inits.isInitialized("member") ? new community.member.entity.QMember(forProperty("member"), inits.get("member")) : null;
        this.room = inits.isInitialized("room") ? new QLasVegasRoom(forProperty("room")) : null;
    }

}

