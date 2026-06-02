CREATE INDEX IDX_BOARD_CREATED_ID
    ON board (created_at, board_id);

CREATE INDEX IDX_BOARD_HID_CREATED_ID
    ON board (hidden_yn, created_at, board_id);
