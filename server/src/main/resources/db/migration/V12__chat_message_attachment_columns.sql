ALTER TABLE chat_messages ADD (
    attachment_url VARCHAR2(1000),
    attachment_name VARCHAR2(255),
    attachment_content_type VARCHAR2(255),
    attachment_size NUMBER(19)
);
