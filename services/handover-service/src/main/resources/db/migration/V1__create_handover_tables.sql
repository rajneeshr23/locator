CREATE TABLE handover_recommendations (
    id UUID PRIMARY KEY,
    delivery_id UUID,
    destination_id UUID,
    recommended_handover_point_id UUID NOT NULL,
    customer_preference_overridden BOOLEAN NOT NULL DEFAULT FALSE,
    override_reason VARCHAR(500),
    candidates_json JSONB NOT NULL,
    excluded_json JSONB NOT NULL DEFAULT '[]'::jsonb,
    created_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE handover_selections (
    id UUID PRIMARY KEY,
    delivery_id UUID NOT NULL,
    destination_id UUID,
    handover_point_id UUID NOT NULL,
    selected_by_user_id UUID NOT NULL,
    override_customer_preference BOOLEAN NOT NULL DEFAULT FALSE,
    reason VARCHAR(300),
    selected_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE handover_feedback_signals (
    point_id UUID PRIMARY KEY,
    successful_handover_count INT NOT NULL DEFAULT 0,
    incorrect_report_count INT NOT NULL DEFAULT 0,
    last_event_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE visual_cue_summaries (
    media_id UUID PRIMARY KEY,
    destination_id UUID,
    entrance_id UUID,
    landmarks_json JSONB NOT NULL DEFAULT '[]'::jsonb,
    detected_text_json JSONB NOT NULL DEFAULT '[]'::jsonb,
    description TEXT,
    confidence DOUBLE PRECISION,
    updated_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE processed_events (
    event_id UUID PRIMARY KEY,
    event_type VARCHAR(128) NOT NULL,
    processed_at TIMESTAMPTZ NOT NULL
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

CREATE INDEX idx_handover_rec_delivery ON handover_recommendations (delivery_id, created_at DESC);
CREATE INDEX idx_handover_sel_delivery ON handover_selections (delivery_id, selected_at DESC);
CREATE INDEX idx_visual_cue_dest ON visual_cue_summaries (destination_id);
CREATE INDEX idx_visual_cue_entrance ON visual_cue_summaries (entrance_id);
CREATE INDEX idx_outbox_events_status_created ON outbox_events (status, created_at);
