CREATE INDEX IDX_COMMENT_BOARD_HID_ID
    ON BOARD_COMMENT (board_id, hidden_yn, comment_id);

CREATE INDEX IDX_COMMENT_HID_CREATED
    ON BOARD_COMMENT (hidden_yn, created_at, comment_id);

CREATE INDEX IDX_COMMENT_CREATED_ID
    ON BOARD_COMMENT (created_at, comment_id);

CREATE INDEX IDX_COMMENT_MEMBER_CREATED
    ON BOARD_COMMENT (member_id, created_at, comment_id);
