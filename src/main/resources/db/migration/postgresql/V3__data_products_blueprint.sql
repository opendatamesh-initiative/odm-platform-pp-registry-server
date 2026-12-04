alter table data_products add column if not exists blueprint jsonb;

create index if not exists idx_data_products_blueprint_uuid on data_products ((blueprint ->> 'blueprintUuid'));
