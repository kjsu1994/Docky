package community.streaming.entity;

import static com.querydsl.core.types.PathMetadataFactory.*;

import com.querydsl.core.types.dsl.*;

import com.querydsl.core.types.PathMetadata;
import javax.annotation.processing.Generated;
import com.querydsl.core.types.Path;
import com.querydsl.core.types.dsl.PathInits;


/**
 * QStreamingVideo is a Querydsl query type for StreamingVideo
 */
@Generated("com.querydsl.codegen.DefaultEntitySerializer")
public class QStreamingVideo extends EntityPathBase<StreamingVideo> {

    private static final long serialVersionUID = -357341133L;

    private static final PathInits INITS = PathInits.DIRECT2;

    public static final QStreamingVideo streamingVideo = new QStreamingVideo("streamingVideo");

    public final community.config.QAuditingFields _super = new community.config.QAuditingFields(this);

    public final StringPath contentType = createString("contentType");

    //inherited
    public final DateTimePath<java.time.LocalDateTime> createdAt = _super.createdAt;

    public final community.member.entity.QMember createdBy;

    public final StringPath description = createString("description");

    public final NumberPath<Long> durationSeconds = createNumber("durationSeconds", Long.class);

    public final StringPath failureReason = createString("failureReason");

    public final NumberPath<Long> fileSize = createNumber("fileSize", Long.class);

    //inherited
    public final DateTimePath<java.time.LocalDateTime> modifiedAt = _super.modifiedAt;

    public final StringPath playlistPath = createString("playlistPath");

    public final StringPath sourceExtension = createString("sourceExtension");

    public final StringPath sourcePath = createString("sourcePath");

    public final EnumPath<StreamingVideo.Status> status = createEnum("status", StreamingVideo.Status.class);

    public final StringPath thumbnailPath = createString("thumbnailPath");

    public final StringPath title = createString("title");

    public final NumberPath<Long> videoId = createNumber("videoId", Long.class);

    public QStreamingVideo(String variable) {
        this(StreamingVideo.class, forVariable(variable), INITS);
    }

    public QStreamingVideo(Path<? extends StreamingVideo> path) {
        this(path.getType(), path.getMetadata(), PathInits.getFor(path.getMetadata(), INITS));
    }

    public QStreamingVideo(PathMetadata metadata) {
        this(metadata, PathInits.getFor(metadata, INITS));
    }

    public QStreamingVideo(PathMetadata metadata, PathInits inits) {
        this(StreamingVideo.class, metadata, inits);
    }

    public QStreamingVideo(Class<? extends StreamingVideo> type, PathMetadata metadata, PathInits inits) {
        super(type, metadata, inits);
        this.createdBy = inits.isInitialized("createdBy") ? new community.member.entity.QMember(forProperty("createdBy"), inits.get("createdBy")) : null;
    }

}

