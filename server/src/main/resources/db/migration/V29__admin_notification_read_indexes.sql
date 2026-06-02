CREATE INDEX IDX_ADMIN_NOTIF_CREATED_ID
    ON ADMIN_NOTIFICATION_TB (created_at, notification_id);

CREATE INDEX IDX_ADMIN_NOTIF_READ_CREATED_ID
    ON ADMIN_NOTIFICATION_TB (read_yn, created_at, notification_id);

CREATE INDEX IDX_ADMIN_NOTIF_TYPE_READ_CREATED_ID
    ON ADMIN_NOTIFICATION_TB (notification_type, read_yn, created_at, notification_id);
