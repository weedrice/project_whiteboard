-- noviis:migration-phase expand
ALTER TABLE posts
    ADD COLUMN view_count_date DATE,
    ADD COLUMN daily_view_count INTEGER NOT NULL DEFAULT 0;
