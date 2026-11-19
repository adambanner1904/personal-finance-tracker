alter table institutions add column sort_order bigint;
alter table accounts add column sort_order bigint;

with positions as (
    select id, row_number() over (partition by user_id order by created_at, id) as position
    from institutions
)
update institutions i set sort_order = p.position from positions p where p.id = i.id;

with positions as (
    select id, row_number() over (partition by institution_id order by created_at, id) as position
    from accounts
)
update accounts a set sort_order = p.position from positions p where p.id = a.id;

alter table institutions
    alter column sort_order set not null,
    add constraint institutions_positive_sort_order check (sort_order > 0),
    add constraint institutions_user_sort_order_key unique (user_id, sort_order)
        deferrable initially deferred;

alter table accounts
    alter column sort_order set not null,
    add constraint accounts_positive_sort_order check (sort_order > 0),
    add constraint accounts_institution_sort_order_key unique (institution_id, sort_order)
        deferrable initially deferred;
