alter table session_ticket_link
    add column relation_type varchar(32) not null default 'TICKET_IDS_EXACT',
    add column confidence_score integer not null default 100,
    add column association_status varchar(16) not null default 'STRONG',
    add column verified boolean,
    add column evidence_fields jsonb not null default '["ticket_ids","udesk_ticket_id"]'::jsonb,
    add constraint ck_ticket_link_confidence check (confidence_score between 0 and 100);

update session_ticket_link
set verified = true
where relation_type = 'TICKET_IDS_EXACT';

create index idx_ticket_link_association_status
    on session_ticket_link(association_status, confidence_score);
