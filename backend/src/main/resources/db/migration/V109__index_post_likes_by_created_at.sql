-- noviis:migration-phase expand

SET lock_timeout = '5s';

-- noviis:online-index idx_post_likes_created_at_post_id
CREATE INDEX CONCURRENTLY idx_post_likes_created_at_post_id
    ON post_likes (created_at, post_id);

RESET lock_timeout;
