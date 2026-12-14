package com.weedrice.whiteboard;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class MigrationFollowupContractTest {

    @Test
    void v62AuditsRawLegacyReferencesBeforeBackfill() throws Exception {
        String sql = migration("V62__audit_legacy_scheduled_post_files.sql");

        assertThat(sql)
                .contains("migration-phase: backfill")
                .contains("legacy_scheduled_post_file_refs_raw")
                .contains("invalid_reference_count")
                .contains("ON COMMIT DROP");
    }

    @Test
    void v63DefinesDurableNotificationLeaseAndRetryState() throws Exception {
        String sql = migration("V63__notification_delivery_jobs.sql");

        assertThat(sql)
                .contains("migration-phase: expand")
                .contains("notification_delivery_jobs")
                .contains("processing_started_at")
                .contains("next_attempt_at")
                .contains("FAILED");
    }

    @Test
    void v64AddsVariantUploadIntentState() throws Exception {
        String sql = migration("V64__file_variant_upload_state.sql");

        assertThat(sql)
                .contains("migration-phase: expand")
                .contains("PENDING_UPLOAD")
                .contains("PENDING_DELETE")
                .contains("idx_file_variants_storage_status_created");
    }

    @Test
    void v87KeepsBoardListedVisibilityCompatibleWithPreviousWriters() throws Exception {
        String sql = migration("V87__add_board_listed_visibility.sql");

        assertThat(sql)
                .contains("-- noviis:migration-phase expand")
                .contains("ADD COLUMN is_listed varchar(1)")
                .contains("CASE WHEN is_public = 'N' THEN 'N' ELSE 'Y' END")
                .doesNotContain("DEFAULT 'Y'")
                .doesNotContain("ALTER COLUMN is_listed SET NOT NULL");
    }

    @Test
    void v104BuildsThePointHistoryTargetIndexOnline() throws Exception {
        String file = "V104__index_point_history_target.sql";
        assertThat(migration(file))
                .contains("-- noviis:migration-phase expand", "SET lock_timeout = '5s'",
                        "-- noviis:online-index idx_point_histories_user_target_type",
                        "CREATE INDEX CONCURRENTLY idx_point_histories_user_target_type",
                        "ON point_histories (user_id, related_type, related_id, type)", "RESET lock_timeout")
                .doesNotContain("IF NOT EXISTS");
        assertThat(migration(file + ".conf").trim()).isEqualTo("executeInTransaction=false");
    }

    @Test
    void v109BuildsTheDailyPostLikeIndexOnline() throws Exception {
        String file = "V109__index_post_likes_by_created_at.sql";
        assertThat(migration(file))
                .contains("-- noviis:migration-phase expand", "SET lock_timeout = '5s'",
                        "-- noviis:online-index idx_post_likes_created_at_post_id",
                        "CREATE INDEX CONCURRENTLY idx_post_likes_created_at_post_id",
                        "ON post_likes (created_at, post_id)", "RESET lock_timeout")
                .doesNotContain("IF NOT EXISTS");
        assertThat(migration(file + ".conf").trim()).isEqualTo("executeInTransaction=false");
    }

    @Test
    void v110LeavesExistingPushSubscriptionsUnboundUntilVerified() throws Exception {
        assertThat(migration("V110__bind_push_subscriptions_to_sessions.sql"))
                .contains("-- noviis:migration-phase expand", "SET LOCAL lock_timeout = '5s'",
                        "ALTER TABLE push_subscriptions ADD COLUMN session_family_id UUID;")
                .doesNotContainPattern("(?i)\\b(UPDATE|DELETE|NOT NULL|DEFAULT)\\b");
    }

    @Test
    void v111KeepsLegacySearchCountsOutOfPublicRankings() throws Exception {
        assertThat(migration("V111__count_public_searches_separately.sql"))
                .contains("-- noviis:migration-phase expand", "SET LOCAL lock_timeout = '5s'",
                        "ALTER TABLE search_statistics ADD COLUMN public_search_count INTEGER;")
                .doesNotContainPattern("(?i)\\b(UPDATE|DELETE|NOT NULL|DEFAULT)\\b");
    }

    private String migration(String fileName) throws Exception {
        return new ClassPathResource("db/migration/" + fileName)
                .getContentAsString(StandardCharsets.UTF_8);
    }
}
