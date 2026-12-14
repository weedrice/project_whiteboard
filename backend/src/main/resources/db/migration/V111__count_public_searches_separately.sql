-- noviis:migration-phase expand
SET LOCAL lock_timeout = '5s';

ALTER TABLE search_statistics ADD COLUMN public_search_count INTEGER;
