CREATE INDEX IDX_CHAT_MSG_ROOM_CREATED_ID
    ON chat_messages (chat_room_id, created_at, message_id);
