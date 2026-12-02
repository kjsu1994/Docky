create sequence member_consent_seq start with 1 increment by 1 nocache nocycle;

create table member_consent_tb (
    consent_id number(19,0) not null,
    created_at timestamp not null,
    modified_at timestamp not null,
    member_id number(19,0) not null,
    consent_type varchar2(60 char) not null,
    granted_yn number(1,0) default 0 not null,
    source varchar2(60 char),
    primary key (consent_id)
);

alter table member_consent_tb
    add constraint uk_member_consent_member_type unique (member_id, consent_type);
