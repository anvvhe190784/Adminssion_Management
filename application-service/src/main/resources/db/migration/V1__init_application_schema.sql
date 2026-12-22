CREATE TABLE applications (
    id UUID PRIMARY KEY,
    applicant_id UUID NOT NULL,
    program_id UUID NOT NULL,
    idempotency_key TEXT UNIQUE,
    status TEXT NOT NULL DEFAULT 'DRAFT'
        CHECK (status IN ('DRAFT','SUBMITTED','DOCUMENT_CHECKING','UNDER_REVIEW','APPROVED','REJECTED','CANCELLED')),
    note TEXT,
    submitted_at TIMESTAMPTZ,
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE UNIQUE INDEX uq_applications_active_applicant_program
    ON applications (applicant_id, program_id)
    WHERE status NOT IN ('CANCELLED', 'REJECTED');

CREATE INDEX idx_applications_applicant_created
    ON applications (applicant_id, created_at);

CREATE INDEX idx_applications_status_updated
    ON applications (status, updated_at);

CREATE TABLE outbox_events (
    id UUID PRIMARY KEY,
    aggregate_id UUID NOT NULL,
    topic TEXT NOT NULL,
    event_key TEXT NOT NULL,
    payload TEXT NOT NULL,
    published BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    published_at TIMESTAMPTZ
);

CREATE INDEX idx_outbox_unpublished
    ON outbox_events (created_at)
    WHERE published = FALSE;

CREATE TABLE shedlock (
    name VARCHAR(64) PRIMARY KEY,
    lock_until TIMESTAMP NOT NULL,
    locked_at TIMESTAMP NOT NULL,
    locked_by VARCHAR(255) NOT NULL
);
