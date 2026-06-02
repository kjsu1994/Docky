CREATE INDEX IDX_ADMIN_SANCTION_CREATED_ID
    ON ADMIN_SANCTION_TB (created_at, sanction_id);

CREATE INDEX IDX_ADMIN_SANCTION_STATUS_CREATED_ID
    ON ADMIN_SANCTION_TB (sanction_status, created_at, sanction_id);

CREATE INDEX IDX_ADMIN_SANCTION_TARGET_CREATED_ID
    ON ADMIN_SANCTION_TB (target_member_id, created_at, sanction_id);

CREATE INDEX IDX_ADMIN_SANCTION_ACTIVE_MEMBER
    ON ADMIN_SANCTION_TB (target_member_id, sanction_status, starts_at, ends_at);
