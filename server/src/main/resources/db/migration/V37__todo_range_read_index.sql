CREATE INDEX IDX_TODO_ITEM_MEMBER_DUE_STATE
    ON todo_item (member_id, due_date, status, created_at, todo_id);
