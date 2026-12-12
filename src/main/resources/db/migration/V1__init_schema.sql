CREATE TABLE IF NOT EXISTS trainers
(
    id             UUID         PRIMARY KEY,
    full_name      VARCHAR(255) NOT NULL,
    email          VARCHAR(320) NOT NULL UNIQUE,
    specialization VARCHAR(255),
    version        BIGINT       NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS members
(
    id      UUID         PRIMARY KEY,
    full_name VARCHAR(255) NOT NULL,
    email   VARCHAR(320) NOT NULL UNIQUE,
    phone   VARCHAR(50),
    version BIGINT       NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS class_sessions
(
    id               UUID         PRIMARY KEY,
    name             VARCHAR(255) NOT NULL,
    trainer_id       UUID         NOT NULL REFERENCES trainers (id),
    start_time       TIMESTAMPTZ  NOT NULL,
    duration_minutes INTEGER      NOT NULL CHECK (duration_minutes BETWEEN 15 AND 480),
    end_time         TIMESTAMPTZ  NOT NULL,
    capacity         INTEGER      NOT NULL CHECK (capacity >= 1),
    status           VARCHAR(20)  NOT NULL CHECK (status IN ('SCHEDULED', 'COMPLETED', 'CANCELLED')),
    version          BIGINT       NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS enrollments
(
    id          UUID        PRIMARY KEY,
    session_id  UUID        NOT NULL REFERENCES class_sessions (id),
    member_id   UUID        NOT NULL REFERENCES members (id),
    status      VARCHAR(20) NOT NULL CHECK (status IN ('ACTIVE', 'CANCELLED')),
    enrolled_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_enrollments_session_member UNIQUE (session_id, member_id)
);

CREATE INDEX IF NOT EXISTS idx_class_sessions_trainer_start_time
    ON class_sessions (trainer_id, start_time);
CREATE INDEX IF NOT EXISTS idx_enrollments_session_id
    ON enrollments (session_id);
CREATE INDEX IF NOT EXISTS idx_enrollments_member_id
    ON enrollments (member_id);
