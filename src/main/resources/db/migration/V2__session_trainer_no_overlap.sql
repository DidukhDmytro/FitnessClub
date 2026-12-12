CREATE EXTENSION IF NOT EXISTS btree_gist;

ALTER TABLE class_sessions
    ADD CONSTRAINT ex_class_sessions_trainer_no_overlap
        EXCLUDE USING gist
            (trainer_id WITH =, tstzrange(start_time, end_time) WITH &&)
            WHERE (status <> 'CANCELLED');
