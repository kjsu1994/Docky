package community.common.projection;

public interface DailyCountProjection {
    Integer getBucketYear();

    Integer getBucketMonth();

    Integer getBucketDay();

    Long getTotalCount();
}
