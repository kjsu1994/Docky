create sequence member_notification_seq start with 1 increment by 1 nocache nocycle;

create table member_notification_tb (
    notification_id number(19,0) not null,
    created_at timestamp not null,
    modified_at timestamp not null,
    member_id number(19,0) not null,
    notification_type varchar2(60 char) not null,
    severity varchar2(20 char) not null,
    title varchar2(200 char) not null,
    message clob,
    link_url varchar2(300 char),
    payload_json clob,
    read_yn number(1,0) default 0 not null,
    primary key (notification_id)
);

create index idx_member_notif_member_created on member_notification_tb (member_id, created_at, notification_id);
create index idx_member_notif_member_read_created on member_notification_tb (member_id, read_yn, created_at, notification_id);
