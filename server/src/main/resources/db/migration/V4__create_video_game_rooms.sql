create sequence video_game_room_seq start with 1 increment by 1 nocache nocycle;
create sequence video_game_room_member_seq start with 1 increment by 1 nocache nocycle;

create table video_game_room_tb (
    video_game_room_id number(19,0) not null,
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
    primary key (video_game_room_id)
);

create table video_game_room_member_tb (
    video_game_room_member_id number(19,0) not null,
    created_at timestamp not null,
    modified_at timestamp not null,
    ready_flag number(1,0) not null,
    seat_no number(10,0) not null,
    member_id number(19,0) not null,
    video_game_room_id number(19,0) not null,
    primary key (video_game_room_member_id)
);

alter table video_game_room_tb
    add constraint uk_vg_room_code unique (game_code, room_code);

alter table video_game_room_member_tb
    add constraint UK_VG_ROOM_MEMBER unique (video_game_room_id, member_id);

alter table video_game_room_member_tb
    add constraint FK_VG_ROOM_MEMBER_MEMBER
        foreign key (member_id) references member (member_id);

alter table video_game_room_member_tb
    add constraint FK_VG_ROOM_MEMBER_ROOM
        foreign key (video_game_room_id) references video_game_room_tb (video_game_room_id);

create index idx_vg_room_game_status_created_id
    on video_game_room_tb (game_code, room_status, created_at, video_game_room_id);

create index idx_vg_room_last_activity
    on video_game_room_tb (room_status, last_activity_at);

create index idx_vg_room_member_room_seat
    on video_game_room_member_tb (video_game_room_id, seat_no);

create index idx_vg_room_member_member_mod
    on video_game_room_member_tb (member_id, modified_at, video_game_room_member_id);

create index idx_vg_room_member_room
    on video_game_room_member_tb (video_game_room_id);
