CREATE INDEX IDX_BOARD_LIKE_MEMBER_BOARD
    ON board_like (member_id, board_id);

CREATE INDEX IDX_COMMENT_LIKE_MEMBER_COMMENT
    ON comment_like (member_id, comment_id);
