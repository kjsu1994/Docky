create sequence invest_portfolio_item_seq start with 1 increment by 1 nocache nocycle;

create table invest_portfolio_item (
    item_id number(19,0) not null,
    created_at timestamp not null,
    modified_at timestamp not null,
    member_id number(19,0) not null,
    market varchar2(2 char) not null,
    symbol varchar2(20 char) not null,
    company_name varchar2(120 char),
    item_type varchar2(20 char) not null,
    quantity number(24,8),
    average_price number(24,8),
    planned_amount number(24,4),
    target_allocation_percent number(9,4),
    risk_budget_percent number(9,4),
    alert_above_price number(24,8),
    alert_below_price number(24,8),
    memo varchar2(500 char),
    primary key (item_id)
);

alter table invest_portfolio_item
    add constraint fk_invest_portfolio_member
        foreign key (member_id) references member (member_id);

alter table invest_portfolio_item
    add constraint uk_invest_portfolio_member_symbol
        unique (member_id, market, symbol);

create index idx_invest_portfolio_member_modified
    on invest_portfolio_item (member_id, modified_at, item_id);
