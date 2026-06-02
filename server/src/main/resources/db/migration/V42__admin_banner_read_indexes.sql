CREATE INDEX IDX_ADMIN_BANNER_ADMIN_READ
    ON ADMIN_BANNER_TB (placement, banner_type, active_yn, priority, created_at, banner_id);

CREATE INDEX IDX_ADMIN_BANNER_PUBLIC_READ
    ON ADMIN_BANNER_TB (active_yn, placement, target_audience, priority, created_at, banner_id);
