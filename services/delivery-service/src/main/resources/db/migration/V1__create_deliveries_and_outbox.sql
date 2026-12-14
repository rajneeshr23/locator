CREATE TABLE deliveries (
    id UUID PRIMARY KEY,
    customer_id UUID NOT NULL,
    delivery_partner_id UUID,
    destination_id UUID NOT NULL,
    selected_handover_point_id UUID,
    status VARCHAR(32) NOT NULL,
    status_notes VARCHAR(300),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    completed_at TIMESTAMPTZ
);

CREATE TABLE outbox_events (
    id UUID PRIMARY KEY,
    aggregate_type VARCHAR(64) NOT NULL,
    aggregate_id UUID NOT NULL,
    event_type VARCHAR(128) NOT NULL,
    event_version INT NOT NULL,
    topic VARCHAR(160) NOT NULL,
    correlation_id VARCHAR(64) NOT NULL,
    payload JSONB NOT NULL,
    status VARCHAR(24) NOT NULL DEFAULT 'PENDING',
    retry_count INT NOT NULL DEFAULT 0,
    last_error TEXT,
    created_at TIMESTAMPTZ NOT NULL,
    published_at TIMESTAMPTZ
);

CREATE INDEX idx_deliveries_customer_id ON deliveries (customer_id);
CREATE INDEX idx_deliveries_partner_id ON deliveries (delivery_partner_id);
CREATE INDEX idx_deliveries_destination_id ON deliveries (destination_id);
CREATE INDEX idx_outbox_events_status_created ON outbox_events (status, created_at);
