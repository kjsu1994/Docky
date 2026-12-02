create index idx_admin_sanction_released_id on admin_sanction_tb (released_at, sanction_id);
create index idx_admin_sanction_audit_at_id on admin_sanction_tb (coalesce(released_at, created_at), sanction_id);
