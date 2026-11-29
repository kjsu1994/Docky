-- Phase 0/1 성능 최적화 및 투자 도메인 DB 정리 마이그레이션 (Oracle 기준, 멱등 실행)
-- 1) 투자 기능 제거: invest_portfolio_item 테이블 및 시퀀스 삭제
-- 2) 인증/회원/토큰/배너/의료지오코딩/FK 핵심 누락 인덱스 13개 추가
-- 3) 선행 컬럼 완전 중복 인덱스 8개 제거
-- 4) Oracle 시퀀스 NOCACHE -> CACHE 50 전환 (INCREMENT BY 1 유지로 JPA allocationSize=1 완전 호환)

DECLARE
    PROCEDURE exec_ignore(p_sql IN VARCHAR2, p_code1 IN NUMBER, p_code2 IN NUMBER DEFAULT 0) IS
    BEGIN
        EXECUTE IMMEDIATE p_sql;
    EXCEPTION
        WHEN OTHERS THEN
            IF SQLCODE NOT IN (p_code1, p_code2) THEN
                RAISE;
            END IF;
    END;
BEGIN
    -- 1. 투자 기능 테이블 및 시퀀스 제거 (ORA-00942: table does not exist, ORA-02289: sequence does not exist)
    exec_ignore('DROP TABLE invest_portfolio_item CASCADE CONSTRAINTS', -942);
    exec_ignore('DROP SEQUENCE invest_portfolio_item_seq', -2289);

    -- 2. 핵심 누락 인덱스 추가 (ORA-00955: name already used, ORA-01408: such column list already indexed)
    exec_ignore('CREATE INDEX idx_member_email ON member (email)', -955, -1408);
    exec_ignore('CREATE INDEX idx_member_status ON member (member_status)', -955, -1408);
    exec_ignore('CREATE INDEX idx_member_level_id ON member (level_id)', -955, -1408);
    exec_ignore('CREATE INDEX idx_member_roles_member ON member_roles (member_member_id)', -955, -1408);
    exec_ignore('CREATE INDEX idx_refresh_token_value ON refresh_token (refresh_token)', -955, -1408);
    exec_ignore('CREATE INDEX idx_level_member_id ON level_tb (member_id)', -955, -1408);
    exec_ignore('CREATE INDEX idx_admin_banner_event_banner_created ON admin_banner_event_tb (banner_id, created_at)', -955, -1408);
    exec_ignore('CREATE INDEX idx_admin_banner_event_created ON admin_banner_event_tb (created_at)', -955, -1408);
    exec_ignore('CREATE INDEX idx_med_geo_queue_claim ON medical_geocode_queue_tb (status, leased_until, attempt_count, medical_geocode_queue_id)', -955, -1408);
    exec_ignore('CREATE INDEX idx_board_like_board ON board_like (board_id)', -955, -1408);
    exec_ignore('CREATE INDEX idx_comment_like_comment ON comment_like (comment_id)', -955, -1408);
    exec_ignore('CREATE INDEX idx_chat_msg_member ON chat_messages (member_id)', -955, -1408);
    exec_ignore('CREATE INDEX idx_bunker_lot_mgmt ON bunker_lot_tb (management_no)', -955, -1408);

    -- 3. 선행 컬럼 중복 인덱스 제거 (ORA-01418: specified index does not exist)
    exec_ignore('DROP INDEX idx_todo_item_member_due_date', -1418);
    exec_ignore('DROP INDEX idx_medical_equipment_lot', -1418);
    exec_ignore('DROP INDEX idx_lv_room_member_room', -1418);
    exec_ignore('DROP INDEX idx_nt_room_member_room', -1418);
    exec_ignore('DROP INDEX idx_tg_room_member_room', -1418);
    exec_ignore('DROP INDEX idx_tg_room_status', -1418);
    exec_ignore('DROP INDEX idx_streaming_video_status', -1418);
    exec_ignore('DROP INDEX idx_vg_room_member_room', -1418);

    -- 4. Oracle 시퀀스 CACHE 50 활성화 (SYS.SEQ$ 동기 디스크 쓰기 감소)
    exec_ignore('ALTER SEQUENCE admin_banner_event_seq CACHE 50', -2289);
    exec_ignore('ALTER SEQUENCE admin_banner_seq CACHE 50', -2289);
    exec_ignore('ALTER SEQUENCE admin_banner_audit_seq CACHE 50', -2289);
    exec_ignore('ALTER SEQUENCE admin_moderation_action_seq CACHE 50', -2289);
    exec_ignore('ALTER SEQUENCE admin_notification_seq CACHE 50', -2289);
    exec_ignore('ALTER SEQUENCE admin_role_audit_seq CACHE 50', -2289);
    exec_ignore('ALTER SEQUENCE admin_sanction_seq CACHE 50', -2289);
    exec_ignore('ALTER SEQUENCE anomaly_action_log_seq CACHE 50', -2289);
    exec_ignore('ALTER SEQUENCE anomaly_incident_seq CACHE 50', -2289);
    exec_ignore('ALTER SEQUENCE anomaly_rule_seq CACHE 50', -2289);
    exec_ignore('ALTER SEQUENCE bunker_lot_seq CACHE 50', -2289);
    exec_ignore('ALTER SEQUENCE content_report_seq CACHE 50', -2289);
    exec_ignore('ALTER SEQUENCE las_vegas_room_member_seq CACHE 50', -2289);
    exec_ignore('ALTER SEQUENCE las_vegas_room_seq CACHE 50', -2289);
    exec_ignore('ALTER SEQUENCE library_lot_seq CACHE 50', -2289);
    exec_ignore('ALTER SEQUENCE medical_equipment_seq CACHE 50', -2289);
    exec_ignore('ALTER SEQUENCE medical_geocode_cache_seq CACHE 50', -2289);
    exec_ignore('ALTER SEQUENCE medical_geocode_queue_seq CACHE 50', -2289);
    exec_ignore('ALTER SEQUENCE medical_lot_seq CACHE 50', -2289);
    exec_ignore('ALTER SEQUENCE member_consent_seq CACHE 50', -2289);
    exec_ignore('ALTER SEQUENCE member_notification_seq CACHE 50', -2289);
    exec_ignore('ALTER SEQUENCE no_thanks_room_member_seq CACHE 50', -2289);
    exec_ignore('ALTER SEQUENCE no_thanks_room_seq CACHE 50', -2289);
    exec_ignore('ALTER SEQUENCE parking_lot_seq CACHE 50', -2289);
    exec_ignore('ALTER SEQUENCE restroom_lot_seq CACHE 50', -2289);
    exec_ignore('ALTER SEQUENCE signup_verification_seq CACHE 50', -2289);
    exec_ignore('ALTER SEQUENCE streaming_video_seq CACHE 50', -2289);
    exec_ignore('ALTER SEQUENCE tabletop_game_room_member_seq CACHE 50', -2289);
    exec_ignore('ALTER SEQUENCE tabletop_game_room_seq CACHE 50', -2289);
    exec_ignore('ALTER SEQUENCE todo_item_seq CACHE 50', -2289);
    exec_ignore('ALTER SEQUENCE video_game_room_member_seq CACHE 50', -2289);
    exec_ignore('ALTER SEQUENCE video_game_room_seq CACHE 50', -2289);
END;
/
