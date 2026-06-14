create sequence admin_banner_audit_seq start with 1 increment by 1 nocache nocycle;

create table admin_banner_audit_tb (
    banner_audit_id number(19,0) not null,
    created_at timestamp not null,
    modified_at timestamp not null,
    banner_id number(19,0),
    action_type varchar2(40 char) not null,
    actor_member_id number(19,0),
    actor_email varchar2(100 char) not null,
    banner_title varchar2(200 char),
    placement varchar2(40 char),
    active_yn number(1,0),
    detail varchar2(1000 char),
    primary key (banner_audit_id)
);

create index idx_admin_banner_audit_created_id on admin_banner_audit_tb (created_at, banner_audit_id);
create index idx_admin_banner_audit_banner_created on admin_banner_audit_tb (banner_id, created_at, banner_audit_id);
