CREATE SEQUENCE signup_verification_seq
    START WITH 1
    INCREMENT BY 1
    NOCACHE
    NOCYCLE;

CREATE TABLE signup_verification (
    signup_verification_id NUMBER(19, 0) PRIMARY KEY,
    email VARCHAR2(255 CHAR) NOT NULL,
    verification_code_hash VARCHAR2(255 CHAR) NOT NULL,
    verified NUMBER(1, 0) DEFAULT 0 NOT NULL,
    expires_at TIMESTAMP(6) NOT NULL,
    verified_at TIMESTAMP(6),
    created_at TIMESTAMP(6),
    modified_at TIMESTAMP(6)
);

CREATE UNIQUE INDEX uk_signup_verification_email
    ON signup_verification (email);
