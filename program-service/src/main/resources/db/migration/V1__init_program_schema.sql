CREATE TABLE programs (
    id             UUID PRIMARY KEY,
    code           TEXT NOT NULL UNIQUE,
    name           TEXT NOT NULL,
    description    TEXT,
    quota          INTEGER NOT NULL CHECK (quota >= 0),
    enrolled_count INTEGER NOT NULL DEFAULT 0 CHECK (enrolled_count >= 0 AND enrolled_count <= quota),
    status         TEXT NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN', 'CLOSED')),
    version        BIGINT NOT NULL DEFAULT 0,
    created_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_programs_status ON programs (status);
CREATE INDEX idx_programs_created_at ON programs (created_at);

INSERT INTO programs (id, code, name, description, quota, enrolled_count, status)
VALUES
    ('11111111-1111-1111-1111-111111111101', 'CS-2026', 'Computer Science', 'Bachelor of Computer Science & Software Engineering', 120, 0, 'OPEN'),
    ('11111111-1111-1111-1111-111111111102', 'DS-2026', 'Data Science', 'Bachelor of Data Science & Artificial Intelligence', 80, 0, 'OPEN'),
    ('11111111-1111-1111-1111-111111111103', 'SEC-2026', 'Cybersecurity', 'Bachelor of Information Security & Network Defense', 60, 0, 'OPEN')
ON CONFLICT (code) DO NOTHING;
