create table hotel (
    id   bigserial primary key,
    name text not null,
    city text not null
);

create table room_type (
    id       bigserial primary key,
    hotel_id bigint  not null references hotel (id),
    name     text    not null,
    capacity integer not null check (capacity > 0)
);

-- One row per room type per night. "available" is decremented when a booking holds the night.
create table inventory (
    id           bigserial primary key,
    room_type_id bigint  not null references room_type (id),
    stay_date    date    not null,
    total        integer not null check (total >= 0),
    available    integer not null,
    -- Safety net: even buggy code cannot oversell or go negative.
    constraint inventory_available_range check (available between 0 and total),
    constraint inventory_room_date_uk unique (room_type_id, stay_date)
);

create table booking (
    id              bigserial primary key,
    idempotency_key varchar(100) not null,
    request_hash    varchar(64)  not null,
    room_type_id    bigint       not null references room_type (id),
    guest_name      text         not null,
    check_in        date         not null,
    check_out       date         not null,
    status          varchar(20)  not null,
    version         bigint       not null default 0,
    created_at      timestamptz  not null default now(),
    updated_at      timestamptz  not null default now(),
    -- The idempotency guarantee lives in the database, not in an "if" in the code.
    constraint booking_idempotency_key_uk unique (idempotency_key),
    constraint booking_dates_ck check (check_out > check_in)
);

-- Transactional outbox: written in the same transaction as the state change.
create table outbox_event (
    id             bigserial primary key,
    aggregate_type varchar(50)  not null,
    aggregate_id   varchar(50)  not null,
    event_type     varchar(100) not null,
    payload        jsonb        not null,
    created_at     timestamptz  not null default now(),
    published_at   timestamptz
);

create index outbox_event_unpublished_idx on outbox_event (id) where published_at is null;
