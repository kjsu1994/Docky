CREATE INDEX IDX_REPORT_REPORTER_CREATED_ID
    ON CONTENT_REPORT_TB (reporter_member_id, created_at, report_id);

CREATE INDEX IDX_REPORT_STATUS_CREATED_ID
    ON CONTENT_REPORT_TB (report_status, created_at, report_id);

CREATE INDEX IDX_REPORT_CREATED_ID
    ON CONTENT_REPORT_TB (created_at, report_id);

CREATE INDEX IDX_REPORT_HANDLED_ID
    ON CONTENT_REPORT_TB (handled_at, report_id);

CREATE INDEX IDX_REPORT_DUPLICATE_OPEN
    ON CONTENT_REPORT_TB (reporter_member_id, target_type, target_id, report_status);

CREATE INDEX IDX_REPORT_TARGET_CREATED_ID
    ON CONTENT_REPORT_TB (target_type, target_id, created_at, report_id);
