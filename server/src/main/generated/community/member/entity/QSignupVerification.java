package community.member.entity;

import static com.querydsl.core.types.PathMetadataFactory.*;

import com.querydsl.core.types.dsl.*;

import com.querydsl.core.types.PathMetadata;
import javax.annotation.processing.Generated;
import com.querydsl.core.types.Path;


/**
 * QSignupVerification is a Querydsl query type for SignupVerification
 */
@Generated("com.querydsl.codegen.DefaultEntitySerializer")
public class QSignupVerification extends EntityPathBase<SignupVerification> {

    private static final long serialVersionUID = 1091460719L;

    public static final QSignupVerification signupVerification = new QSignupVerification("signupVerification");

    public final community.config.QAuditingFields _super = new community.config.QAuditingFields(this);

    //inherited
    public final DateTimePath<java.time.LocalDateTime> createdAt = _super.createdAt;

    public final StringPath email = createString("email");

    public final DateTimePath<java.time.LocalDateTime> expiresAt = createDateTime("expiresAt", java.time.LocalDateTime.class);

    //inherited
    public final DateTimePath<java.time.LocalDateTime> modifiedAt = _super.modifiedAt;

    public final NumberPath<Long> signupVerificationId = createNumber("signupVerificationId", Long.class);

    public final StringPath verificationCodeHash = createString("verificationCodeHash");

    public final BooleanPath verified = createBoolean("verified");

    public final DateTimePath<java.time.LocalDateTime> verifiedAt = createDateTime("verifiedAt", java.time.LocalDateTime.class);

    public QSignupVerification(String variable) {
        super(SignupVerification.class, forVariable(variable));
    }

    public QSignupVerification(Path<? extends SignupVerification> path) {
        super(path.getType(), path.getMetadata());
    }

    public QSignupVerification(PathMetadata metadata) {
        super(SignupVerification.class, metadata);
    }

}

