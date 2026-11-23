-- Existing accounts deliberately remain unclassified until their owner assigns a category.
alter table accounts add column category text;
alter table accounts add constraint accounts_category_check
    check (category in ('LiquidCapital', 'LongTermSavings', 'HouseDeposit', 'Pension'));
