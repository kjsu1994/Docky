alter table member add (
    password_reset_required number(1,0) default 0 not null,
    temporary_password_expires_at timestamp,
    credentials_invalidated_at timestamp
);

alter table signup_verification add (
    purpose varchar2(30 char) default 'SIGNUP' not null
);

alter table signup_verification
    drop constraint UK_SIGNUP_VERIFICATION_EMAIL;

alter table signup_verification
    add constraint UK_SIGNUP_VERIFICATION_EMAIL_PURPOSE unique (email, purpose);

create index idx_signup_verification_purpose_email on signup_verification (purpose, email);
