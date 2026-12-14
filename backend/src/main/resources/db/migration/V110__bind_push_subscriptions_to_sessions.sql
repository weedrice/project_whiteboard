-- noviis:migration-phase expand
SET LOCAL lock_timeout = '5s';

ALTER TABLE push_subscriptions ADD COLUMN session_family_id UUID;
