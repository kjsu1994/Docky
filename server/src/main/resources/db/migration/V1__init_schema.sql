-- CommunityServer re-open baseline schema. New empty Oracle schemas run only this V1 migration.
-- Re-open data was migrated separately; future schema changes start at V2.

create sequence admin_banner_event_seq start with 1 increment by 1 nocache nocycle;
create sequence admin_banner_seq start with 1 increment by 1 nocache nocycle;
create sequence admin_moderation_action_seq start with 1 increment by 1 nocache nocycle;
create sequence admin_notification_seq start with 1 increment by 1 nocache nocycle;
create sequence admin_role_audit_seq start with 1 increment by 1 nocache nocycle;
create sequence admin_sanction_seq start with 1 increment by 1 nocache nocycle;
create sequence anomaly_action_log_seq start with 1 increment by 1 nocache nocycle;
create sequence anomaly_incident_seq start with 1 increment by 1 nocache nocycle;
create sequence anomaly_rule_seq start with 1 increment by 1 nocache nocycle;
create sequence bunker_lot_seq start with 1 increment by 1 nocache nocycle;
create sequence content_report_seq start with 1 increment by 1 nocache nocycle;
create sequence las_vegas_room_member_seq start with 1 increment by 1 nocache nocycle;
create sequence las_vegas_room_seq start with 1 increment by 1 nocache nocycle;
create sequence library_lot_seq start with 1 increment by 1 nocache nocycle;
create sequence medical_equipment_seq start with 1 increment by 1 nocache nocycle;
create sequence medical_geocode_cache_seq start with 1 increment by 1 nocache nocycle;
create sequence medical_geocode_queue_seq start with 1 increment by 1 nocache nocycle;
create sequence medical_lot_seq start with 1 increment by 1 nocache nocycle;
create sequence no_thanks_room_member_seq start with 1 increment by 1 nocache nocycle;
create sequence no_thanks_room_seq start with 1 increment by 1 nocache nocycle;
create sequence parking_lot_seq start with 1 increment by 1 nocache nocycle;
create sequence restroom_lot_seq start with 1 increment by 1 nocache nocycle;
create sequence signup_verification_seq start with 1 increment by 1 nocache nocycle;
create sequence streaming_video_seq start with 1 increment by 1 nocache nocycle;
create sequence tabletop_game_room_member_seq start with 1 increment by 1 nocache nocycle;
create sequence tabletop_game_room_seq start with 1 increment by 1 nocache nocycle;
create sequence todo_item_seq start with 1 increment by 1 nocache nocycle;

    create table admin_banner_event_tb (
       banner_event_id number(19,0) not null,
        created_at timestamp not null,
        modified_at timestamp not null,
        banner_id number(19,0) not null,
        client_ip varchar2(80 char),
        event_type varchar2(20 char) not null,
        member_email varchar2(100 char),
        member_id number(19,0),
        placement varchar2(40 char),
        user_agent varchar2(500 char),
        primary key (banner_event_id)
    );

    create table admin_banner_tb (
       banner_id number(19,0) not null,
        created_at timestamp not null,
        modified_at timestamp not null,
        active_yn number(1,0) not null,
        ad_provider varchar2(30 char),
        adsense_client varchar2(80 char),
        adsense_slot varchar2(40 char),
        banner_type varchar2(20 char) not null,
        cta_text varchar2(60 char),
        description varchar2(1000 char),
        end_at timestamp,
        image_url varchar2(500 char),
        link_url varchar2(500 char),
        placement varchar2(40 char) not null,
        priority number(10,0) not null,
        render_mode varchar2(20 char) not null,
        start_at timestamp,
        target_audience varchar2(20 char) not null,
        title varchar2(200 char) not null,
        primary key (banner_id)
    );

    create table admin_moderation_action_tb (
       moderation_action_id number(19,0) not null,
        created_at timestamp not null,
        modified_at timestamp not null,
        action_type varchar2(40 char) not null,
        actor_email varchar2(100 char) not null,
        actor_member_id number(19,0) not null,
        reason varchar2(500 char),
        target_id number(19,0) not null,
        target_type varchar2(20 char) not null,
        primary key (moderation_action_id)
    );

    create table admin_notification_tb (
       notification_id number(19,0) not null,
        created_at timestamp not null,
        modified_at timestamp not null,
        link_url varchar2(300 char),
        message clob,
        notification_type varchar2(60 char) not null,
        payload_json clob,
        read_yn number(1,0) not null,
        severity varchar2(20 char) not null,
        title varchar2(200 char) not null,
        primary key (notification_id)
    );

    create table admin_role_audit_tb (
       role_audit_id number(19,0) not null,
        created_at timestamp not null,
        modified_at timestamp not null,
        after_roles varchar2(500 char) not null,
        before_roles varchar2(500 char) not null,
        change_reason varchar2(300 char),
        changed_by_email varchar2(100 char) not null,
        changed_by_member_id number(19,0) not null,
        target_email varchar2(100 char) not null,
        target_member_id number(19,0) not null,
        primary key (role_audit_id)
    );

    create table admin_sanction_tb (
       sanction_id number(19,0) not null,
        created_at timestamp not null,
        modified_at timestamp not null,
        ends_at timestamp,
        reason varchar2(500 char) not null,
        release_reason varchar2(500 char),
        released_at timestamp,
        released_by_email varchar2(100 char),
        released_by_member_id number(19,0),
        sanction_status varchar2(30 char) not null,
        sanction_type varchar2(40 char) not null,
        starts_at timestamp not null,
        target_member_id number(19,0) not null,
        primary key (sanction_id)
    );

    create table anomaly_action_log_tb (
       action_log_id number(19,0) not null,
        action_type varchar2(80 char) not null,
        actor varchar2(100 char) not null,
        created_at timestamp not null,
        description clob not null,
        incident_id number(19,0) not null,
        primary key (action_log_id)
    );

    create table anomaly_incident_tb (
       incident_id number(19,0) not null,
        created_at timestamp not null,
        modified_at timestamp not null,
        action_taken varchar2(80 char),
        actor_id varchar2(120 char) not null,
        assignee varchar2(100 char),
        event_count number(19,0) not null,
        hard_limit_per_minute number(19,0) not null,
        incident_status varchar2(30 char) not null,
        limit_exceeded number(1,0) not null,
        metric varchar2(100 char) not null,
        note clob,
        resolved_at timestamp,
        z_score double precision not null,
        z_score_exceeded number(1,0) not null,
        primary key (incident_id)
    );

    create table anomaly_rule_tb (
       rule_id number(19,0) not null,
        enabled number(1,0) not null,
        hard_limit_per_minute number(19,0) not null,
        metric varchar2(100 char) not null,
        updated_at timestamp not null,
        updated_by varchar2(100 char),
        zscore_threshold double precision not null,
        primary key (rule_id)
    );

    create table board (
       board_id number(19,0) generated by default on null as identity,
        created_at timestamp not null,
        modified_at timestamp not null,
        board_creator varchar2(255 char),
        contents CLOB not null,
        creator_level number(10,0) not null,
        delegate_image_path varchar2(255 char),
        hidden_yn number(1,0) not null,
        kind_of_board varchar2(20 char),
        like_count number(10,0) not null,
        moderate_reason varchar2(500 char),
        moderated_at timestamp,
        moderated_by varchar2(100 char),
        title varchar2(100 char) not null,
        view_count integer default 0 not null,
        member_id number(19,0),
        primary key (board_id)
    );

    create table board_comment (
       comment_id number(19,0) generated by default on null as identity,
        created_at timestamp not null,
        modified_at timestamp not null,
        contents varchar2(2000 char) not null,
        creator_level number(10,0) not null,
        hidden_yn number(1,0) not null,
        like_count number(10,0) not null,
        moderate_reason varchar2(500 char),
        moderated_at timestamp,
        moderated_by varchar2(100 char),
        board_id number(19,0),
        member_id number(19,0),
        primary key (comment_id)
    );

    create table board_like (
       board_like_id number(19,0) generated by default on null as identity,
        b_like_status number(1,0) not null,
        board_id number(19,0),
        member_id number(19,0),
        primary key (board_like_id)
    );

    create table bunker_lot_tb (
       bunker_lot_id number(19,0) not null,
        created_at timestamp not null,
        modified_at timestamp not null,
        coordinate_x double precision,
        coordinate_y double precision,
        data_update_type varchar2(20 char),
        data_updated_at varchar2(40 char),
        designation_date date,
        facility_area_sqm double precision,
        facility_category varchar2(120 char),
        facility_location varchar2(40 char),
        facility_name varchar2(300 char) not null,
        full_address varchar2(500 char),
        last_modified_at varchar2(40 char),
        latitude double precision,
        local_gov_code varchar2(40 char),
        longitude double precision,
        management_no varchar2(120 char) not null,
        max_capacity number(10,0),
        operation_status varchar2(80 char),
        release_date date,
        road_address varchar2(500 char),
        road_zip_code varchar2(20 char),
        constraint PK_BUNKER_LOT_TB primary key (bunker_lot_id)
    );

    create table chat_messages (
       message_id number(19,0) generated by default on null as identity,
        created_at timestamp not null,
        modified_at timestamp not null,
        attachment_content_type varchar2(255 char),
        attachment_name varchar2(255 char),
        attachment_size number(19,0),
        attachment_url varchar2(1000 char),
        content CLOB not null,
        message_type varchar2(255 char) not null,
        chat_room_id number(19,0),
        member_id number(19,0),
        primary key (message_id)
    );

    create table chat_room_members (
       chat_room_member_id number(19,0) generated by default on null as identity,
        created_at timestamp not null,
        modified_at timestamp not null,
        unread_count number(10,0) not null,
        chat_room_id number(19,0),
        member_id number(19,0),
        primary key (chat_room_member_id)
    );

    create table chat_rooms (
       chat_room_id number(19,0) generated by default on null as identity,
        created_at timestamp not null,
        modified_at timestamp not null,
        title varchar2(255 char) not null,
        room_type varchar2(255 char),
        primary key (chat_room_id)
    );

    create table comment_like (
       comment_like_id number(19,0) generated by default on null as identity,
        c_like_status number(1,0) not null,
        comment_id number(19,0),
        member_id number(19,0),
        primary key (comment_like_id)
    );

    create table content_report_tb (
       report_id number(19,0) not null,
        created_at timestamp not null,
        modified_at timestamp not null,
        admin_note clob,
        detail clob,
        handled_at timestamp,
        handled_by varchar2(100 char),
        reason varchar2(120 char) not null,
        report_status varchar2(30 char) not null,
        target_id number(19,0) not null,
        target_type varchar2(20 char) not null,
        reporter_member_id number(19,0) not null,
        primary key (report_id)
    );

    create table las_vegas_room_member_tb (
       las_vegas_room_member_id number(19,0) not null,
        created_at timestamp not null,
        modified_at timestamp not null,
        ready_flag number(1,0) not null,
        seat_no number(10,0) not null,
        member_id number(19,0) not null,
        las_vegas_room_id number(19,0) not null,
        primary key (las_vegas_room_member_id)
    );

    create table las_vegas_room_tb (
       las_vegas_room_id number(19,0) not null,
        created_at timestamp not null,
        modified_at timestamp not null,
        chat_room_id number(19,0) not null,
        current_round_no number(10,0),
        ended_at timestamp,
        host_member_id number(19,0) not null,
        last_activity_at timestamp not null,
        max_players number(10,0) not null,
        min_players number(10,0) not null,
        room_code varchar2(36 char) not null,
        room_status varchar2(20 char) not null,
        round_count number(10,0) not null,
        started_at timestamp,
        title varchar2(120 char) not null,
        turn_time_seconds number(10,0) not null,
        primary key (las_vegas_room_id)
    );

    create table level_tb (
       level_id number(19,0) generated by default on null as identity,
        level_value integer default 1 not null,
        level_exp integer default 0 not null,
        required_exp integer default 100 not null,
        total_exp integer default 0 not null,
        user_name varchar2(255 char),
        member_id number(19,0),
        primary key (level_id)
    );

    create table level_xp_ledger_tb (
       ledger_id number(19,0) generated by default on null as identity,
        created_at timestamp not null,
        modified_at timestamp not null,
        base_exp number(10,0) not null,
        event_key varchar2(120 char),
        event_type varchar2(40 char) not null,
        granted_exp number(10,0) not null,
        penalty_exp number(10,0) not null,
        reason varchar2(255 char),
        reference_id varchar2(80 char),
        reference_type varchar2(40 char),
        source_ip varchar2(64 char),
        member_id number(19,0) not null,
        primary key (ledger_id)
    );

    create table library_lot_tb (
       library_lot_id number(19,0) not null,
        created_at timestamp not null,
        modified_at timestamp not null,
        book_count number(10,0),
        building_area double precision,
        closed_day varchar2(500 char),
        data_base_date date,
        holiday_end varchar2(60 char),
        holiday_start varchar2(60 char),
        homepage_url varchar2(500 char),
        latitude double precision,
        lendable_count number(10,0),
        lendable_days number(10,0),
        library_name varchar2(300 char) not null,
        library_type varchar2(120 char),
        longitude double precision,
        non_book_count number(10,0),
        operator_name varchar2(200 char),
        phone_number varchar2(80 char),
        provider_code varchar2(80 char),
        provider_name varchar2(200 char),
        reading_seat_count number(10,0),
        road_address varchar2(500 char),
        saturday_end varchar2(60 char),
        saturday_start varchar2(60 char),
        serial_count number(10,0),
        sido_name varchar2(120 char),
        sigungu_name varchar2(120 char),
        site_area double precision,
        weekday_end varchar2(60 char),
        weekday_start varchar2(60 char),
        constraint PK_LIBRARY_LOT_TB primary key (library_lot_id)
    );

    create table medical_equipment_tb (
       medical_equipment_id number(19,0) not null,
        created_at timestamp not null,
        modified_at timestamp not null,
        equipment_category_code varchar2(40 char),
        equipment_category_name varchar2(160 char),
        equipment_count number(10,0),
        equipment_type_code varchar2(40 char),
        equipment_type_name varchar2(240 char),
        institution_code varchar2(300 char) not null,
        model_name varchar2(500 char),
        permit_no varchar2(120 char),
        medical_lot_id number(19,0) not null,
        constraint PK_MEDICAL_EQUIPMENT_TB primary key (medical_equipment_id)
    );

    create table medical_geocode_cache_tb (
       medical_geocode_cache_id number(19,0) not null,
        created_at timestamp not null,
        modified_at timestamp not null,
        address_hash varchar2(64 char) not null,
        attempt_count number(10,0),
        last_error varchar2(500 char),
        last_tried_at timestamp,
        latitude double precision,
        longitude double precision,
        normalized_address varchar2(500 char) not null,
        status varchar2(30 char) not null,
        constraint PK_MEDICAL_GEOCODE_CACHE_TB primary key (medical_geocode_cache_id)
    );

    create table medical_geocode_queue_tb (
       medical_geocode_queue_id number(19,0) not null,
        created_at timestamp not null,
        modified_at timestamp not null,
        attempt_count number(10,0),
        last_error varchar2(500 char),
        last_tried_at timestamp,
        leased_by varchar2(120 char),
        leased_until timestamp,
        seed_address varchar2(500 char),
        status varchar2(30 char) not null,
        medical_lot_id number(19,0) not null,
        constraint PK_MEDICAL_GEOCODE_QUEUE_TB primary key (medical_geocode_queue_id)
    );

    create table medical_lot_tb (
       medical_lot_id number(19,0) not null,
        created_at timestamp not null,
        modified_at timestamp not null,
        department_name varchar2(200 char),
        equipment_type_count number(10,0),
        institution_code varchar2(300 char) not null,
        institution_name varchar2(300 char) not null,
        institution_type varchar2(120 char),
        latitude double precision,
        longitude double precision,
        model_count number(10,0),
        opened_at date,
        primary_equipment_category varchar2(160 char),
        primary_equipment_category_code varchar2(40 char),
        region_address varchar2(220 char),
        road_address varchar2(500 char),
        sido_name varchar2(80 char),
        sigungu_name varchar2(120 char),
        total_equipment_count number(10,0),
        constraint PK_MEDICAL_LOT_TB primary key (medical_lot_id)
    );

    create table member (
       member_id number(19,0) generated by default on null as identity,
        created_at timestamp not null,
        modified_at timestamp not null,
        address varchar2(200 char),
        auth_provider varchar2(20 char) not null,
        board_count integer default 0 not null,
        comment_count integer default 0 not null,
        email varchar2(255 char),
        member_status varchar2(20 char) not null,
        name varchar2(255 char),
        password varchar2(255 char),
        phone varchar2(255 char),
        point integer default 0 not null,
        profile_url varchar2(255 char),
        tree_count integer default 0 not null,
        level_id number(19,0),
        primary key (member_id)
    );

    create table member_roles (
       member_member_id number(19,0) not null,
        roles varchar2(255 char)
    );

    create table no_thanks_room_member_tb (
       no_thanks_room_member_id number(19,0) not null,
        created_at timestamp not null,
        modified_at timestamp not null,
        ready_flag number(1,0) not null,
        seat_no number(10,0) not null,
        member_id number(19,0) not null,
        no_thanks_room_id number(19,0) not null,
        primary key (no_thanks_room_member_id)
    );

    create table no_thanks_room_tb (
       no_thanks_room_id number(19,0) not null,
        created_at timestamp not null,
        modified_at timestamp not null,
        chat_room_id number(19,0) not null,
        ended_at timestamp,
        host_member_id number(19,0) not null,
        last_activity_at timestamp not null,
        max_players number(10,0) not null,
        min_players number(10,0) not null,
        room_code varchar2(36 char) not null,
        room_status varchar2(20 char) not null,
        start_chip_count number(10,0) not null,
        started_at timestamp,
        title varchar2(120 char) not null,
        turn_time_seconds number(10,0) not null,
        primary key (no_thanks_room_id)
    );

    create table parking_lot_tb (
       parking_lot_id number(19,0) not null,
        created_at timestamp not null,
        modified_at timestamp not null,
        accessible_yn varchar2(1 char),
        base_fee number(10,0),
        base_time_minutes number(10,0),
        data_base_date date,
        day_ticket_fee number(10,0),
        day_ticket_time_minutes number(10,0),
        extra_fee number(10,0),
        extra_time_minutes number(10,0),
        fee_info varchar2(40 char),
        holiday_end varchar2(20 char),
        holiday_start varchar2(20 char),
        latitude double precision,
        longitude double precision,
        lot_address varchar2(500 char),
        management_no varchar2(80 char) not null,
        monthly_fee number(10,0),
        operation_days varchar2(120 char),
        parking_category varchar2(40 char),
        parking_name varchar2(200 char) not null,
        parking_spaces number(10,0),
        parking_type varchar2(40 char),
        payment_method varchar2(200 char),
        phone_number varchar2(80 char),
        provider_code varchar2(40 char),
        provider_name varchar2(200 char),
        road_address varchar2(500 char),
        saturday_end varchar2(20 char),
        saturday_start varchar2(20 char),
        weekday_end varchar2(20 char),
        weekday_start varchar2(20 char),
        constraint PK_PARKING_LOT_TB primary key (parking_lot_id)
    );

    create table refresh_token (
       refresh_token_id number(19,0) generated by default on null as identity,
        refresh_token varchar2(255 char) not null,
        primary key (refresh_token_id)
    );

    create table restroom_lot_tb (
       restroom_lot_id number(19,0) not null,
        created_at timestamp not null,
        modified_at timestamp not null,
        data_base_date date,
        diaper_change_yn varchar2(1 char),
        emergency_bell_yn varchar2(1 char),
        entrance_cctv_yn varchar2(1 char),
        female_disabled_toilet_count number(10,0),
        female_toilet_count number(10,0),
        latitude double precision,
        longitude double precision,
        lot_address varchar2(500 char),
        male_disabled_toilet_count number(10,0),
        male_toilet_count number(10,0),
        male_urinal_count number(10,0),
        management_no varchar2(80 char) not null,
        manager_name varchar2(200 char),
        opening_time varchar2(120 char),
        opening_time_detail varchar2(500 char),
        ownership_type varchar2(120 char),
        phone_number varchar2(80 char),
        restroom_name varchar2(300 char) not null,
        restroom_type varchar2(80 char),
        road_address varchar2(500 char),
        constraint PK_RESTROOM_LOT_TB primary key (restroom_lot_id)
    );

    create table signup_verification (
       signup_verification_id number(19,0) not null,
        created_at timestamp not null,
        modified_at timestamp not null,
        email varchar2(255 char) not null,
        expires_at timestamp not null,
        verification_code_hash varchar2(255 char) not null,
        verified number(1,0) not null,
        verified_at timestamp,
        primary key (signup_verification_id)
    );

    create table streaming_video (
       video_id number(19,0) not null,
        created_at timestamp not null,
        modified_at timestamp not null,
        content_type varchar2(255 char),
        description varchar2(1000 char),
        duration_seconds number(19,0),
        failure_reason clob,
        file_size number(19,0) not null,
        playlist_path varchar2(1000 char),
        source_extension varchar2(20 char) not null,
        source_path varchar2(1000 char) not null,
        status varchar2(20 char) not null,
        thumbnail_path varchar2(1000 char),
        title varchar2(200 char) not null,
        created_by number(19,0) not null,
        primary key (video_id)
    );

    create table tabletop_game_room_member_tb (
       tabletop_game_room_member_id number(19,0) not null,
        created_at timestamp not null,
        modified_at timestamp not null,
        ready_flag number(1,0) not null,
        seat_no number(10,0) not null,
        member_id number(19,0) not null,
        tabletop_game_room_id number(19,0) not null,
        primary key (tabletop_game_room_member_id)
    );

    create table tabletop_game_room_tb (
       tabletop_game_room_id number(19,0) not null,
        created_at timestamp not null,
        modified_at timestamp not null,
        chat_room_id number(19,0) not null,
        ended_at timestamp,
        game_code varchar2(30 char) not null,
        game_state_json CLOB,
        host_member_id number(19,0) not null,
        last_activity_at timestamp not null,
        max_players number(10,0) not null,
        min_players number(10,0) not null,
        room_code varchar2(36 char) not null,
        room_status varchar2(20 char) not null,
        started_at timestamp,
        title varchar2(120 char) not null,
        turn_time_seconds number(10,0) not null,
        variant_code varchar2(50 char) not null,
        primary key (tabletop_game_room_id)
    );

    create table todo_item (
       todo_id number(19,0) not null,
        created_at timestamp not null,
        modified_at timestamp not null,
        completed_at timestamp,
        due_date date not null,
        status varchar2(20 char) not null,
        title varchar2(200 char) not null,
        member_id number(19,0) not null,
        constraint CK_TODO_ITEM_STATUS check (status in ('TODO', 'DONE')),
        primary key (todo_id)
    );

    create table upload_file (
       file_id number(19,0) generated by default on null as identity,
        file_name varchar2(255 char),
        image_path varchar2(255 char),
        board_id number(19,0),
        primary key (file_id)
    );
create index idx_admin_banner_admin_read on admin_banner_tb (placement, banner_type, active_yn, priority, created_at, banner_id);
create index idx_admin_banner_public_read on admin_banner_tb (active_yn, placement, target_audience, priority, created_at, banner_id);
create index idx_admin_mod_action_created_id on admin_moderation_action_tb (created_at, moderation_action_id);
create index idx_admin_notif_created_id on admin_notification_tb (created_at, notification_id);
create index idx_admin_notif_read_created_id on admin_notification_tb (read_yn, created_at, notification_id);
create index idx_admin_notif_type_read_created_id on admin_notification_tb (notification_type, read_yn, created_at, notification_id);
create index idx_admin_role_audit_created_id on admin_role_audit_tb (created_at, role_audit_id);
create index idx_admin_sanction_created_id on admin_sanction_tb (created_at, sanction_id);
create index idx_admin_sanction_status_created_id on admin_sanction_tb (sanction_status, created_at, sanction_id);
create index idx_admin_sanction_target_created_id on admin_sanction_tb (target_member_id, created_at, sanction_id);
create index idx_admin_sanction_active_member on admin_sanction_tb (target_member_id, sanction_status, starts_at, ends_at);
create index idx_anomaly_action_log_created_id on anomaly_action_log_tb (created_at, action_log_id);
create index idx_anomaly_action_log_incident_created_id on anomaly_action_log_tb (incident_id, created_at, action_log_id);
create index idx_anomaly_incident_created_id on anomaly_incident_tb (created_at, incident_id);
create index idx_anomaly_incident_status_created_id on anomaly_incident_tb (incident_status, created_at, incident_id);
create index idx_anomaly_incident_resolved_id on anomaly_incident_tb (resolved_at, incident_id);
create index idx_anomaly_incident_created_actor on anomaly_incident_tb (created_at, actor_id);

    alter table anomaly_rule_tb 
       add constraint UK_nah03mx7w3ckeoisjphff55v6 unique (metric);
create index idx_board_kind_hid_created on board (kind_of_board, hidden_yn, created_at, board_id);
create index idx_board_kind_hid_rank on board (kind_of_board, hidden_yn, like_count, view_count, created_at, board_id);
create index idx_board_member_hid_created on board (member_id, hidden_yn, created_at, board_id);
create index idx_board_created_id on board (created_at, board_id);
create index idx_board_hid_created_id on board (hidden_yn, created_at, board_id);
create index idx_comment_board_hid_id on board_comment (board_id, hidden_yn, comment_id);
create index idx_comment_hid_created on board_comment (hidden_yn, created_at, comment_id);
create index idx_comment_created_id on board_comment (created_at, comment_id);
create index idx_comment_member_created on board_comment (member_id, created_at, comment_id);
create index idx_board_like_member_board on board_like (member_id, board_id);
create index idx_chat_msg_room_created_id on chat_messages (chat_room_id, created_at, message_id);
create index idx_chat_rm_member_mod on chat_room_members (member_id, modified_at, chat_room_id, chat_room_member_id);
create index idx_chat_rm_room_member on chat_room_members (chat_room_id, member_id);
create index idx_comment_like_member_comment on comment_like (member_id, comment_id);
create index idx_report_reporter_created_id on content_report_tb (reporter_member_id, created_at, report_id);
create index idx_report_status_created_id on content_report_tb (report_status, created_at, report_id);
create index idx_report_created_id on content_report_tb (created_at, report_id);
create index idx_report_handled_id on content_report_tb (handled_at, report_id);
create index idx_report_duplicate_open on content_report_tb (reporter_member_id, target_type, target_id, report_status);
create index idx_report_target_created_id on content_report_tb (target_type, target_id, created_at, report_id);
create index idx_lv_room_member_room_seat on las_vegas_room_member_tb (las_vegas_room_id, seat_no);
create index idx_lv_room_member_member_mod on las_vegas_room_member_tb (member_id, modified_at, las_vegas_room_member_id);

    alter table las_vegas_room_member_tb 
       add constraint UK_LV_ROOM_MEMBER unique (las_vegas_room_id, member_id);
create index idx_lv_room_status_created_id on las_vegas_room_tb (room_status, created_at, las_vegas_room_id);
create index idx_lv_room_last_activity on las_vegas_room_tb (room_status, last_activity_at);

    alter table las_vegas_room_tb 
       add constraint UK_LV_ROOM_CODE unique (room_code);
create index idx_level_total_rank on level_tb (total_exp, level_value, level_id);
create index idx_level_xp_member_created_id on level_xp_ledger_tb (member_id, created_at, ledger_id);
create index idx_level_xp_member_event_created_id on level_xp_ledger_tb (member_id, event_type, created_at, ledger_id);
create index idx_level_xp_member_event_key on level_xp_ledger_tb (member_id, event_key);
create index idx_med_equip_lot_detail on medical_equipment_tb (medical_lot_id, equipment_category_name, equipment_type_name, model_name, medical_equipment_id);

    alter table medical_geocode_cache_tb 
       add constraint UK_MEDICAL_GEOCODE_CACHE_HASH unique (address_hash);
create index idx_member_tree_rank on member (tree_count, member_id);
create index idx_nt_room_member_room_seat on no_thanks_room_member_tb (no_thanks_room_id, seat_no);
create index idx_nt_room_member_member_mod on no_thanks_room_member_tb (member_id, modified_at, no_thanks_room_member_id);

    alter table no_thanks_room_member_tb 
       add constraint UK_NT_ROOM_MEMBER unique (no_thanks_room_id, member_id);
create index idx_nt_room_status_created_id on no_thanks_room_tb (room_status, created_at, no_thanks_room_id);
create index idx_nt_room_last_activity on no_thanks_room_tb (room_status, last_activity_at);

    alter table no_thanks_room_tb 
       add constraint UK_NT_ROOM_CODE unique (room_code);

    alter table parking_lot_tb 
       add constraint UK_PARKING_LOT_TB_MGMT unique (management_no);

    alter table restroom_lot_tb 
       add constraint UK_RESTROOM_LOT_TB_MGMT unique (management_no);

    alter table signup_verification 
       add constraint UK_SIGNUP_VERIFICATION_EMAIL unique (email);
create index idx_streaming_video_created_id on streaming_video (created_at, video_id);
create index idx_streaming_video_status_created_id on streaming_video (status, created_at, video_id);
create index idx_tg_room_member_room_seat on tabletop_game_room_member_tb (tabletop_game_room_id, seat_no);
create index idx_tg_room_member_member_mod on tabletop_game_room_member_tb (member_id, modified_at, tabletop_game_room_member_id);

    alter table tabletop_game_room_member_tb 
       add constraint UK_TG_ROOM_MEMBER unique (tabletop_game_room_id, member_id);
create index idx_tg_room_game_status_created_id on tabletop_game_room_tb (game_code, room_status, created_at, tabletop_game_room_id);
create index idx_tg_room_last_activity on tabletop_game_room_tb (room_status, last_activity_at);
create index idx_todo_item_member_due_state on todo_item (member_id, due_date, status, created_at, todo_id);
create index idx_upload_file_board_file on upload_file (board_id, file_id);

-- Supplemental indexes preserved from the pre-rebaseline Flyway chain.
create index idx_parking_lot_coord on parking_lot_tb (latitude, longitude);
create index idx_parking_lot_name on parking_lot_tb (parking_name);
create index idx_restroom_lot_coord on restroom_lot_tb (latitude, longitude);
create index idx_restroom_lot_name on restroom_lot_tb (restroom_name);
create index idx_library_lot_coord on library_lot_tb (latitude, longitude);
create index idx_library_lot_name on library_lot_tb (library_name);
create index idx_library_lot_type on library_lot_tb (library_type);
create index idx_bunker_lot_coord on bunker_lot_tb (latitude, longitude);
create index idx_bunker_lot_name on bunker_lot_tb (facility_name);
create index idx_bunker_lot_status on bunker_lot_tb (operation_status);
create index idx_bunker_lot_category on bunker_lot_tb (facility_category);
create unique index uk_medical_lot_code on medical_lot_tb (institution_code);
create index idx_medical_lot_coord on medical_lot_tb (latitude, longitude);
create index idx_medical_lot_name on medical_lot_tb (institution_name);
create index idx_medical_lot_type on medical_lot_tb (institution_type);
create index idx_medical_equipment_lot on medical_equipment_tb (medical_lot_id);
create index idx_medical_equipment_inst on medical_equipment_tb (institution_code);
create unique index uk_medical_geocode_queue_lot on medical_geocode_queue_tb (medical_lot_id);
create index idx_medical_geocode_queue_status on medical_geocode_queue_tb (status);
create index idx_medical_geocode_queue_leased_until on medical_geocode_queue_tb (leased_until);
create index idx_medical_geocode_cache_status on medical_geocode_cache_tb (status);
create index idx_streaming_video_status on streaming_video (status);
create index idx_streaming_video_created_by on streaming_video (created_by);
create index idx_lv_room_member_room on las_vegas_room_member_tb (las_vegas_room_id);
create index idx_nt_room_member_room on no_thanks_room_member_tb (no_thanks_room_id);
create unique index uk_tg_room_code on tabletop_game_room_tb (game_code, room_code);
create index idx_tg_room_status on tabletop_game_room_tb (game_code, room_status);
create index idx_tg_room_member_room on tabletop_game_room_member_tb (tabletop_game_room_id);
create index idx_todo_item_member_due_date on todo_item (member_id, due_date);

    alter table admin_sanction_tb 
       add constraint FKmj3ws6srp8hb0q2all84trnc1 
       foreign key (target_member_id) 
       references member;

    alter table anomaly_action_log_tb 
       add constraint FKfmuu58gf9ghj56evtweca9ysj 
       foreign key (incident_id) 
       references anomaly_incident_tb;

    alter table board 
       add constraint FKsds8ox89wwf6aihinar49rmfy 
       foreign key (member_id) 
       references member;

    alter table board_comment 
       add constraint FKke01v1gkigv4065kfl3aavje6 
       foreign key (board_id) 
       references board;

    alter table board_comment 
       add constraint FK64jss2hm62irnkve3pm5qmv5d 
       foreign key (member_id) 
       references member;

    alter table board_like 
       add constraint FKk7rxm8vl1ptqqhwdj2sjmlpvq 
       foreign key (board_id) 
       references board;

    alter table board_like 
       add constraint FKtigew3m6h54wecu5udc0p3qik 
       foreign key (member_id) 
       references member;

    alter table chat_messages 
       add constraint FKbcsxusjp1v4rd8879fhvq8ssb 
       foreign key (chat_room_id) 
       references chat_rooms;

    alter table chat_messages 
       add constraint FKl76gdexyj9p5o4wmts9hx7muw 
       foreign key (member_id) 
       references member;

    alter table chat_room_members 
       add constraint FK6x7kwk21yt5odfxv5ubbrmo0h 
       foreign key (chat_room_id) 
       references chat_rooms;

    alter table chat_room_members 
       add constraint FKb8loxg45rk5vh1wckd0vb6nfe 
       foreign key (member_id) 
       references member;

    alter table comment_like 
       add constraint FK6snvf4wxxcr95xh43escphp1a 
       foreign key (comment_id) 
       references board_comment;

    alter table comment_like 
       add constraint FKjtrao5djvpcj49cxcmbenif3g 
       foreign key (member_id) 
       references member;

    alter table content_report_tb 
       add constraint FKbjeqf6o0mjqh28xfat5005b3n 
       foreign key (reporter_member_id) 
       references member;

    alter table las_vegas_room_member_tb 
       add constraint FK_LV_ROOM_MEMBER_MEMBER 
       foreign key (member_id) 
       references member;

    alter table las_vegas_room_member_tb 
       add constraint FK_LV_ROOM_MEMBER_ROOM 
       foreign key (las_vegas_room_id) 
       references las_vegas_room_tb;

    alter table medical_equipment_tb 
       add constraint FK_MEDICAL_EQUIPMENT_LOT 
       foreign key (medical_lot_id) 
       references medical_lot_tb;

    alter table medical_geocode_queue_tb 
       add constraint FK_MEDICAL_GEOCODE_QUEUE_LOT 
       foreign key (medical_lot_id) 
       references medical_lot_tb;

    alter table member 
       add constraint FK76n7xs21839j13xhgnwgoav2m 
       foreign key (level_id) 
       references level_tb;

    alter table member_roles 
       add constraint FKruptm2dtwl95mfks4bnhv828k 
       foreign key (member_member_id) 
       references member;

    alter table no_thanks_room_member_tb 
       add constraint FK_NT_ROOM_MEMBER_MEMBER 
       foreign key (member_id) 
       references member;

    alter table no_thanks_room_member_tb 
       add constraint FK_NT_ROOM_MEMBER_ROOM 
       foreign key (no_thanks_room_id) 
       references no_thanks_room_tb;

    alter table streaming_video 
       add constraint FK_STREAMING_VIDEO_MEMBER 
       foreign key (created_by) 
       references member;

    alter table tabletop_game_room_member_tb 
       add constraint FK_TG_ROOM_MEMBER_MEMBER 
       foreign key (member_id) 
       references member;

    alter table tabletop_game_room_member_tb 
       add constraint FK_TG_ROOM_MEMBER_ROOM 
       foreign key (tabletop_game_room_id) 
       references tabletop_game_room_tb;

    alter table todo_item 
       add constraint FK_TODO_ITEM_MEMBER 
       foreign key (member_id) 
       references member;

    alter table upload_file 
       add constraint FK3gnkkwvdgucoijp01j1rp0xwy 
       foreign key (board_id) 
       references board;

