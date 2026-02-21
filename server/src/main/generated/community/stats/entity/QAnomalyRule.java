package community.stats.entity;

import static com.querydsl.core.types.PathMetadataFactory.*;

import com.querydsl.core.types.dsl.*;

import com.querydsl.core.types.PathMetadata;
import javax.annotation.processing.Generated;
import com.querydsl.core.types.Path;


/**
 * QAnomalyRule is a Querydsl query type for AnomalyRule
 */
@Generated("com.querydsl.codegen.DefaultEntitySerializer")
public class QAnomalyRule extends EntityPathBase<AnomalyRule> {

    private static final long serialVersionUID = -611272952L;

    public static final QAnomalyRule anomalyRule = new QAnomalyRule("anomalyRule");

    public final BooleanPath enabled = createBoolean("enabled");

    public final NumberPath<Long> hardLimitPerMinute = createNumber("hardLimitPerMinute", Long.class);

    public final StringPath metric = createString("metric");

    public final NumberPath<Long> ruleId = createNumber("ruleId", Long.class);

    public final DateTimePath<java.time.LocalDateTime> updatedAt = createDateTime("updatedAt", java.time.LocalDateTime.class);

    public final StringPath updatedBy = createString("updatedBy");

    public final NumberPath<Double> zScoreThreshold = createNumber("zScoreThreshold", Double.class);

    public QAnomalyRule(String variable) {
        super(AnomalyRule.class, forVariable(variable));
    }

    public QAnomalyRule(Path<? extends AnomalyRule> path) {
        super(path.getType(), path.getMetadata());
    }

    public QAnomalyRule(PathMetadata metadata) {
        super(AnomalyRule.class, metadata);
    }

}

