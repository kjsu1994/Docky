CREATE SEQUENCE TODO_ITEM_SEQ
    START WITH 1
    INCREMENT BY 1
    NOCACHE
    NOCYCLE;

CREATE TABLE todo_item (
    todo_id NUMBER(19, 0) PRIMARY KEY,
    member_id NUMBER(19, 0) NOT NULL,
    title VARCHAR2(200 CHAR) NOT NULL,
    status VARCHAR2(20 CHAR) DEFAULT 'TODO' NOT NULL,
    due_date DATE NOT NULL,
    completed_at TIMESTAMP(6),
    created_at TIMESTAMP(6),
    modified_at TIMESTAMP(6),
    CONSTRAINT fk_todo_item_member FOREIGN KEY (member_id) REFERENCES member (member_id),
    CONSTRAINT ck_todo_item_status CHECK (status IN ('TODO', 'DONE'))
);

CREATE INDEX idx_todo_item_member_due_date
    ON todo_item (member_id, due_date);
