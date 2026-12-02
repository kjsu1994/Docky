delete from board_like
where board_like_id in (
    select board_like_id
    from (
        select board_like_id,
               row_number() over (
                   partition by member_id, board_id
                   order by board_like_id desc
               ) as rn
        from board_like
        where member_id is not null
          and board_id is not null
    )
    where rn > 1
);

delete from comment_like
where comment_like_id in (
    select comment_like_id
    from (
        select comment_like_id,
               row_number() over (
                   partition by member_id, comment_id
                   order by comment_like_id desc
               ) as rn
        from comment_like
        where member_id is not null
          and comment_id is not null
    )
    where rn > 1
);

update board b
set b.like_count = (
    select count(*)
    from board_like bl
    where bl.board_id = b.board_id
      and bl.b_like_status <> 0
);

update board_comment c
set c.like_count = (
    select count(*)
    from comment_like cl
    where cl.comment_id = c.comment_id
      and cl.c_like_status <> 0
);

drop index idx_board_like_member_board;
drop index idx_comment_like_member_comment;

alter table board_like
    add constraint uk_board_like_member_board unique (member_id, board_id);

alter table comment_like
    add constraint uk_comment_like_member_comment unique (member_id, comment_id);
