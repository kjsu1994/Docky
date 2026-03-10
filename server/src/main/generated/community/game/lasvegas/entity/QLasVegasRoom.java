package community.game.lasvegas.entity;

import static com.querydsl.core.types.PathMetadataFactory.*;

import com.querydsl.core.types.dsl.*;

import com.querydsl.core.types.PathMetadata;
import javax.annotation.processing.Generated;
import com.querydsl.core.types.Path;


/**
 * QLasVegasRoom is a Querydsl query type for LasVegasRoom
 */
@Generated("com.querydsl.codegen.DefaultEntitySerializer")
public class QLasVegasRoom extends EntityPathBase<LasVegasRoom> {

    private static final long serialVersionUID = 2005855175L;

    public static final QLasVegasRoom lasVegasRoom = new QLasVegasRoom("lasVegasRoom");

    public final community.config.QAuditingFields _super = new community.config.QAuditingFields(this);

    public final NumberPath<Long> chatRoomId = createNumber("chatRoomId", Long.class);

    //inherited
    public final DateTimePath<java.time.LocalDateTime> createdAt = _super.createdAt;

    public final NumberPath<Integer> currentRoundNo = createNumber("currentRoundNo", Integer.class);

    public final DateTimePath<java.time.LocalDateTime> endedAt = createDateTime("endedAt", java.time.LocalDateTime.class);

    public final NumberPath<Long> hostMemberId = createNumber("hostMemberId", Long.class);

    public final NumberPath<Long> lasVegasRoomId = createNumber("lasVegasRoomId", Long.class);

    public final NumberPath<Integer> maxPlayers = createNumber("maxPlayers", Integer.class);

    public final NumberPath<Integer> minPlayers = createNumber("minPlayers", Integer.class);

    //inherited
    public final DateTimePath<java.time.LocalDateTime> modifiedAt = _super.modifiedAt;

    public final StringPath roomCode = createString("roomCode");

    public final EnumPath<LasVegasRoom.RoomStatus> roomStatus = createEnum("roomStatus", LasVegasRoom.RoomStatus.class);

    public final NumberPath<Integer> roundCount = createNumber("roundCount", Integer.class);

    public final DateTimePath<java.time.LocalDateTime> startedAt = createDateTime("startedAt", java.time.LocalDateTime.class);

    public final StringPath title = createString("title");

    public final NumberPath<Integer> turnTimeSeconds = createNumber("turnTimeSeconds", Integer.class);

    public QLasVegasRoom(String variable) {
        super(LasVegasRoom.class, forVariable(variable));
    }

    public QLasVegasRoom(Path<? extends LasVegasRoom> path) {
        super(path.getType(), path.getMetadata());
    }

    public QLasVegasRoom(PathMetadata metadata) {
        super(LasVegasRoom.class, metadata);
    }

}

