CREATE INDEX IDX_CHAT_RM_MEMBER_MOD
    ON chat_room_members (member_id, modified_at, chat_room_id, chat_room_member_id);

CREATE INDEX IDX_CHAT_RM_ROOM_MEMBER
    ON chat_room_members (chat_room_id, member_id);
