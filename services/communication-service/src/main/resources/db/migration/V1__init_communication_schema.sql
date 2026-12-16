CREATE TABLE IF NOT EXISTS conversations (
    id UUID PRIMARY KEY,
    delivery_id UUID NOT NULL,
    customer_id UUID NOT NULL,
    delivery_partner_id UUID NOT NULL,
    customer_language VARCHAR(16) NOT NULL DEFAULT 'en',
    partner_language VARCHAR(16) NOT NULL DEFAULT 'en',
    status VARCHAR(24) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_conversations_delivery_id UNIQUE (delivery_id)
);

CREATE INDEX IF NOT EXISTS idx_conversations_customer ON conversations (customer_id, updated_at DESC);
CREATE INDEX IF NOT EXISTS idx_conversations_partner ON conversations (delivery_partner_id, updated_at DESC);

CREATE TABLE IF NOT EXISTS messages (
    id UUID PRIMARY KEY,
    conversation_id UUID NOT NULL REFERENCES conversations (id) ON DELETE CASCADE,
    delivery_id UUID NOT NULL,
    sender_id UUID NOT NULL,
    sender_role VARCHAR(32) NOT NULL,
    original_text VARCHAR(2000) NOT NULL,
    source_language VARCHAR(16) NOT NULL,
    translated_text VARCHAR(2000),
    target_language VARCHAR(16),
    translation_status VARCHAR(32) NOT NULL,
    translation_provider VARCHAR(64),
    preserved_entities_json TEXT NOT NULL DEFAULT '[]',
    template_key VARCHAR(128),
    delivery_status VARCHAR(24) NOT NULL DEFAULT 'SENT',
    client_message_id VARCHAR(64),
    delivered_at TIMESTAMPTZ,
    read_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_messages_client_dedup UNIQUE (conversation_id, client_message_id)
);

CREATE INDEX IF NOT EXISTS idx_messages_conversation_created ON messages (conversation_id, created_at ASC);

CREATE TABLE IF NOT EXISTS outbox_events (
    id UUID PRIMARY KEY,
    aggregate_type VARCHAR(64) NOT NULL,
    aggregate_id UUID NOT NULL,
    event_type VARCHAR(128) NOT NULL,
    event_version INT NOT NULL,
    topic VARCHAR(128) NOT NULL,
    correlation_id VARCHAR(64) NOT NULL,
    payload TEXT NOT NULL,
    status VARCHAR(24) NOT NULL,
    retry_count INT NOT NULL DEFAULT 0,
    last_error TEXT,
    created_at TIMESTAMPTZ NOT NULL,
    published_at TIMESTAMPTZ
);

CREATE INDEX IF NOT EXISTS idx_comm_outbox_status_created ON outbox_events (status, created_at ASC);
