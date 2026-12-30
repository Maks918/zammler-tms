-- Schema from docs/requirements.md §6. All timestamps are stored in UTC.

CREATE TABLE clients (
    id                     bigserial    PRIMARY KEY,
    name                   varchar(200) NOT NULL,
    contact_phone          varchar(20),
    default_pickup_address varchar(500),
    created_at             timestamptz  NOT NULL,
    CONSTRAINT uq_clients_name UNIQUE (name)
);

CREATE TABLE users (
    id            bigserial    PRIMARY KEY,
    email         varchar(200) NOT NULL,
    password_hash varchar(100) NOT NULL,
    full_name     varchar(200) NOT NULL,
    phone         varchar(20),
    role          varchar(20)  NOT NULL,
    client_id     bigint,
    active        boolean      NOT NULL DEFAULT true,
    created_at    timestamptz  NOT NULL,
    CONSTRAINT uq_users_email UNIQUE (email),
    CONSTRAINT fk_users_client FOREIGN KEY (client_id) REFERENCES clients (id),
    CONSTRAINT ck_users_role CHECK (role IN ('ADMIN', 'DISPATCHER', 'CLIENT', 'COURIER')),
    -- client_id is required for role CLIENT and empty for the others
    CONSTRAINT ck_users_client_id CHECK ((role = 'CLIENT') = (client_id IS NOT NULL))
);

-- Source of the digits in TMS-000123; the text is formatted in the application
CREATE SEQUENCE order_number_seq;

CREATE TABLE orders (
    id               bigserial     PRIMARY KEY,
    number           varchar(20)   NOT NULL,
    client_id        bigint        NOT NULL,
    created_by       bigint        NOT NULL,
    sender_name      varchar(200)  NOT NULL,
    sender_phone     varchar(20)   NOT NULL,
    pickup_address   varchar(500)  NOT NULL,
    recipient_name   varchar(200)  NOT NULL,
    recipient_phone  varchar(20)   NOT NULL,
    delivery_address varchar(500)  NOT NULL,
    delivery_date    date          NOT NULL,
    window_from      time          NOT NULL,
    window_to        time          NOT NULL,
    description      varchar(500)  NOT NULL,
    weight_kg        numeric(6, 2),
    status           varchar(20)   NOT NULL,
    courier_id       bigint,
    delivery_code    varchar(4)    NOT NULL,
    code_attempts    int           NOT NULL DEFAULT 0,
    attempt_count    int           NOT NULL DEFAULT 0,
    tracking_token   uuid          NOT NULL,
    comment          varchar(1000),
    created_at       timestamptz   NOT NULL,
    updated_at       timestamptz   NOT NULL,
    delivered_at     timestamptz,
    version          int           NOT NULL DEFAULT 0,
    CONSTRAINT uq_orders_number UNIQUE (number),
    -- also serves as the index on tracking_token
    CONSTRAINT uq_orders_tracking_token UNIQUE (tracking_token),
    CONSTRAINT fk_orders_client FOREIGN KEY (client_id) REFERENCES clients (id),
    CONSTRAINT fk_orders_created_by FOREIGN KEY (created_by) REFERENCES users (id),
    CONSTRAINT fk_orders_courier FOREIGN KEY (courier_id) REFERENCES users (id),
    CONSTRAINT ck_orders_status CHECK (status IN (
        'CREATED', 'ASSIGNED', 'PICKED_UP', 'DELIVERED',
        'DELIVERY_FAILED', 'RETURNING', 'RETURNED', 'CANCELLED'))
);

CREATE INDEX ix_orders_status_delivery_date ON orders (status, delivery_date);
CREATE INDEX ix_orders_courier_status ON orders (courier_id, status);
CREATE INDEX ix_orders_client ON orders (client_id);

CREATE TABLE order_status_history (
    id          bigserial     PRIMARY KEY,
    order_id    bigint        NOT NULL,
    from_status varchar(20),
    to_status   varchar(20)   NOT NULL,
    changed_by  bigint        NOT NULL,
    changed_at  timestamptz   NOT NULL,
    reason      varchar(50),
    comment     varchar(1000),
    courier_id  bigint,
    CONSTRAINT fk_history_order FOREIGN KEY (order_id) REFERENCES orders (id),
    CONSTRAINT fk_history_changed_by FOREIGN KEY (changed_by) REFERENCES users (id),
    CONSTRAINT fk_history_courier FOREIGN KEY (courier_id) REFERENCES users (id),
    CONSTRAINT ck_history_from_status CHECK (from_status IN (
        'CREATED', 'ASSIGNED', 'PICKED_UP', 'DELIVERED',
        'DELIVERY_FAILED', 'RETURNING', 'RETURNED', 'CANCELLED')),
    CONSTRAINT ck_history_to_status CHECK (to_status IN (
        'CREATED', 'ASSIGNED', 'PICKED_UP', 'DELIVERED',
        'DELIVERY_FAILED', 'RETURNING', 'RETURNED', 'CANCELLED'))
);

CREATE INDEX ix_history_order ON order_status_history (order_id);
