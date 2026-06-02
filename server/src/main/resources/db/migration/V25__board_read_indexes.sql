CREATE INDEX IDX_BOARD_KIND_HID_CREATED
    ON board (kind_of_board, hidden_yn, created_at, board_id);

CREATE INDEX IDX_BOARD_KIND_HID_RANK
    ON board (kind_of_board, hidden_yn, like_count, view_count, created_at, board_id);

CREATE INDEX IDX_BOARD_MEMBER_HID_CREATED
    ON board (member_id, hidden_yn, created_at, board_id);
