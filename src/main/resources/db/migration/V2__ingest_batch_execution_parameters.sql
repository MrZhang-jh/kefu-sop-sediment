alter table ingest_batch
    add column execution_parameters jsonb not null default '{}'::jsonb;
