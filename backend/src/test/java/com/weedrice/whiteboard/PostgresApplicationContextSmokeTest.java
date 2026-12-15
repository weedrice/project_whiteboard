package com.weedrice.whiteboard;

import com.weedrice.whiteboard.domain.badge.entity.UserBadge;
import com.weedrice.whiteboard.domain.badge.repository.BadgeRepository;
import com.weedrice.whiteboard.domain.badge.repository.UserBadgeRepository;
import com.weedrice.whiteboard.domain.badge.service.BadgeService;
import com.weedrice.whiteboard.domain.comment.entity.Comment;
import com.weedrice.whiteboard.domain.comment.repository.CommentRepository;
import com.weedrice.whiteboard.domain.comment.service.CommentQueryService;
import com.weedrice.whiteboard.domain.post.service.PostListReadService;
import com.weedrice.whiteboard.domain.user.service.UserProfileService;
import com.weedrice.whiteboard.domain.user.service.UserSecurityService;
import com.weedrice.whiteboard.domain.user.service.UserSettingsService;
import com.weedrice.whiteboard.global.exception.ErrorCode;
import org.springframework.data.domain.PageRequest;
import com.weedrice.whiteboard.domain.auth.service.OAuthSignupTicketService;
import com.weedrice.whiteboard.domain.auth.service.TokenHashService;
import com.weedrice.whiteboard.domain.auth.service.VerificationCodeService;
import com.weedrice.whiteboard.domain.auth.service.LoginClientMetadata;
import com.weedrice.whiteboard.domain.auth.service.PasswordResetService;
import com.weedrice.whiteboard.domain.auth.service.SessionTokenService;
import com.weedrice.whiteboard.domain.auth.entity.VerificationPurpose;
import com.weedrice.whiteboard.domain.auth.repository.VerificationSendLockRepository;
import com.weedrice.whiteboard.domain.user.entity.User;
import com.weedrice.whiteboard.domain.user.repository.UserRepository;
import com.weedrice.whiteboard.domain.user.service.UserWritableResolver;
import com.weedrice.whiteboard.domain.post.repository.PopularPostAggregationLockRepository;
import com.weedrice.whiteboard.domain.board.repository.BoardVisitRepository;
import com.weedrice.whiteboard.domain.board.repository.BoardRepository;
import com.weedrice.whiteboard.domain.board.entity.Board;
import com.weedrice.whiteboard.domain.board.constant.BoardPolicyConstants;
import com.weedrice.whiteboard.domain.notification.service.KeywordSubscriptionService;
import com.weedrice.whiteboard.domain.notification.config.WebPushProperties;
import com.weedrice.whiteboard.domain.notification.dto.PushSubscriptionRequest;
import com.weedrice.whiteboard.domain.notification.service.PushSubscriptionService;
import com.weedrice.whiteboard.domain.notification.repository.PushSubscriptionRepository;
import com.weedrice.whiteboard.domain.user.service.UserSessionService;
import com.weedrice.whiteboard.domain.auth.dto.TokenResponse;
import com.weedrice.whiteboard.domain.notification.repository.NotificationDeliveryJobRepository;
import com.weedrice.whiteboard.domain.notification.entity.NotificationDeliveryJob;
import com.weedrice.whiteboard.domain.notification.dto.NotificationEvent;
import com.weedrice.whiteboard.domain.notification.constant.NotificationSourceType;
import com.weedrice.whiteboard.domain.notification.constant.NotificationType;
import com.weedrice.whiteboard.domain.post.entity.Post;
import com.weedrice.whiteboard.domain.post.repository.PostRepository;
import com.weedrice.whiteboard.domain.tag.entity.PostTag;
import com.weedrice.whiteboard.domain.tag.entity.Tag;
import com.weedrice.whiteboard.domain.tag.repository.PostTagRepository;
import com.weedrice.whiteboard.domain.tag.repository.TagRepository;
import com.weedrice.whiteboard.global.exception.BusinessException;
import com.weedrice.whiteboard.global.security.CustomUserDetails;
import com.weedrice.whiteboard.global.security.SessionAuthenticationToken;
import com.weedrice.whiteboard.global.security.JwtTokenProvider;
import com.weedrice.whiteboard.global.security.SecurityAuthorities;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;
import org.flywaydb.core.api.configuration.FluentConfiguration;
import org.flywaydb.database.postgresql.PostgreSQLConfigurationExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;

import java.util.List;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = "web-push.allowed-hosts=push.example.test")
@ActiveProfiles("postgres-smoke")
@EnabledIfEnvironmentVariable(named = "POSTGRES_SMOKE_TEST", matches = "true")
class PostgresApplicationContextSmokeTest {

    private static final String POSTGRES_TRANSACTIONAL_LOCK_PROPERTY =
            "flyway.postgresql.transactional.lock";

    @Autowired
    private PopularPostAggregationLockRepository aggregationLockRepository;

    @Autowired
    private VerificationSendLockRepository verificationSendLockRepository;

    @Autowired
    private OAuthSignupTicketService ticketService;

    @Autowired
    private TokenHashService tokenHashService;

    @Autowired
    private VerificationCodeService verificationCodeService;

    @Autowired
    private SessionTokenService sessionTokenService;

    @Autowired
    private PasswordResetService passwordResetService;

    @Autowired
    private UserSecurityService userSecurityService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private UserWritableResolver userWritableResolver;

    @Autowired
    private BoardVisitRepository boardVisitRepository;

    @Autowired
    private BoardRepository boardRepository;

    @Autowired
    private KeywordSubscriptionService keywordSubscriptionService;

    @Autowired
    private PushSubscriptionService pushSubscriptionService;

    @Autowired
    private PushSubscriptionRepository pushSubscriptions;

    @Autowired
    private WebPushProperties webPushProperties;

    @Autowired
    private UserSessionService userSessionService;

    @Autowired
    private NotificationDeliveryJobRepository notificationDeliveryJobRepository;

    @Autowired
    private PostRepository postRepository;

    @Autowired
    private TagRepository tagRepository;

    @Autowired
    private PostTagRepository postTagRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private Flyway flyway;

    @Autowired
    private UserSettingsService userSettingsService;

    @Autowired
    private UserProfileService userProfileService;

    @Autowired
    private PostListReadService postListReadService;

    @Autowired
    private CommentQueryService commentQueryService;

    @Autowired
    private CommentRepository commentRepository;

    @Autowired
    private BadgeService badgeService;

    @Autowired
    private BadgeRepository badgeRepository;

    @Autowired
    private UserBadgeRepository userBadgeRepository;

    @Autowired
    private Clock clock;

    @Test
    void contextLoadsWithPostgresMigrations() {
        assertFalse(flyway.getConfigurationExtension(PostgreSQLConfigurationExtension.class)
                .isTransactionalLock());
    }

    @Test
    @Transactional
    void dailyPostViewsAndLikesUseTheMigratedCountersAndPublicLandingQueries() {
        String suffix = uniqueSuffix();
        User user = userRepository.saveAndFlush(User.builder()
                .loginId("landing-" + suffix).email("landing-" + suffix + "@example.com")
                .password("encoded").displayName("Landing " + suffix).build());
        Board board = boardRepository.saveAndFlush(Board.builder()
                .boardName("Landing " + suffix).boardUrl("landing-" + suffix).creator(user).build());
        Post post = postRepository.saveAndFlush(Post.builder()
                .title("Landing counters").contents("Public content").board(board).user(user).build());
        Long postId = post.getPostId();
        LocalDate today = LocalDate.of(2035, 4, 12);
        LocalDate yesterday = today.minusDays(1);
        LocalDateTime start = today.atStartOfDay();
        LocalDateTime end = start.plusDays(1);
        String inquiryUrl = BoardPolicyConstants.INQUIRY_BOARD_URL;
        long originalViews = postRepository.countPublicLandingPostStats(start, end, yesterday.atStartOfDay(), inquiryUrl)
                .getPostViewsToday();
        long originalLikes = postRepository.countPublicLandingPostLikes(start, end, inquiryUrl);

        postRepository.incrementViewCount(postId, yesterday);
        postRepository.incrementViewCount(postId, today);
        postRepository.incrementViewCount(postId, today);
        postRepository.incrementViewCount(postId, yesterday);
        jdbcTemplate.update("""
                INSERT INTO post_likes (user_id, post_id, created_at, modified_at) VALUES (?, ?, ?, ?)
                """, user.getUserId(), postId, start, start);

        assertEquals(4, postRepository.findViewCountByPostId(postId));
        assertEquals(originalViews + 2, postRepository.countPublicLandingPostStats(
                start, end, yesterday.atStartOfDay(), inquiryUrl).getPostViewsToday());
        assertEquals(originalLikes + 1, postRepository.countPublicLandingPostLikes(start, end, inquiryUrl));
    }

    @Test
    @Transactional
    void authorCursorSharesRedriveIdsWhileRemainingInvisibleToPreviousWorkers() {
        Long boardJob = jdbcTemplate.queryForObject("""
                INSERT INTO semantic_search_reindex_jobs (scope_type, scope_id, content_phase)
                VALUES ('BOARD', 9103103, 'POST') RETURNING reindex_job_id
                """, Long.class);
        Long authorJob = jdbcTemplate.queryForObject("""
                INSERT INTO semantic_search_author_reindex_jobs (scope_type, scope_id, content_phase)
                VALUES ('AUTHOR', 9103103, 'POST') RETURNING reindex_job_id
                """, Long.class);
        assertNotEquals(boardJob, authorJob);
        assertEquals(0, jdbcTemplate.update("""
                UPDATE semantic_search_reindex_jobs SET status='PROCESSING'
                WHERE reindex_job_id=? AND status='PENDING'
                """, authorJob));
        assertEquals("PENDING", jdbcTemplate.queryForObject("""
                SELECT status FROM semantic_search_author_reindex_jobs WHERE reindex_job_id=?
                """, String.class, authorJob));
    }

    @Test
    void profilePrivacyMigrationPreservesExistingSettingsAndLegacyInsertDefaults() throws Exception {
        String schema = "profile_privacy_migration_" + UUID.randomUUID().toString().replace("-", "");
        jdbcTemplate.execute("CREATE SCHEMA " + schema);
        try (Connection connection = dataSource.getConnection()) {
            String originalSchema = connection.getSchema();
            try {
                postgresFlyway(schema, connection)
                        .target(MigrationVersion.fromVersion("99"))
                        .load().migrate();
                connection.setSchema(schema);
                JdbcTemplate isolated = new JdbcTemplate(new SingleConnectionDataSource(connection, true));
                isolated.update("""
                        INSERT INTO users
                            (user_id, created_at, modified_at, display_name, email, is_email_verified,
                             is_super_admin, login_id, password, status)
                        VALUES
                            (10001, NOW(), NOW(), 'Privacy Existing', 'privacy-existing@example.com', 'Y',
                             'N', 'privacy-existing', 'encoded', 'ACTIVE'),
                            (10002, NOW(), NOW(), 'Privacy Legacy', 'privacy-legacy@example.com', 'Y',
                             'N', 'privacy-legacy', 'encoded', 'ACTIVE')
                        """);
                String legacyInsert = """
                        INSERT INTO user_settings
                            (user_id, created_at, modified_at, theme, language, timezone, hide_nsfw, push_enabled)
                        VALUES (?, NOW(), NOW(), 'DARK', 'en', 'UTC', 'N', 'Y')
                        """;
                isolated.update(legacyInsert, 10001L);

                postgresFlyway(schema, connection)
                        .target(MigrationVersion.fromVersion("100"))
                        .load().migrate();
                isolated.update(legacyInsert, 10002L);
                assertEquals("N", isolated.queryForObject(
                        "SELECT config_value FROM global_configs WHERE config_key = 'PROFILE_PRIVACY_ENABLED'",
                        String.class));

                for (Long userId : List.of(10001L, 10002L)) {
                    assertEquals(Map.of(
                                    "profile_overview_public", "Y", "profile_posts_public", "Y",
                                    "profile_comments_public", "Y", "theme", "DARK", "language", "en",
                                    "timezone", "UTC", "hide_nsfw", "N", "push_enabled", "Y"),
                            isolated.queryForMap("""
                                    SELECT profile_overview_public, profile_posts_public, profile_comments_public,
                                           theme, language, timezone, hide_nsfw, push_enabled
                                    FROM user_settings WHERE user_id = ?
                                    """, userId));
                }
                assertEquals(3, isolated.queryForObject("""
                        SELECT COUNT(*) FROM information_schema.columns
                        WHERE table_schema = ? AND table_name = 'user_settings'
                          AND column_name IN ('profile_overview_public', 'profile_posts_public', 'profile_comments_public')
                          AND is_nullable = 'NO' AND character_maximum_length = 1
                        """, Integer.class, schema));
            } finally {
                discardTemporaryTables(connection);
                connection.setSchema(originalSchema);
            }
        } finally {
            jdbcTemplate.execute("DROP SCHEMA IF EXISTS " + schema + " CASCADE");
        }
    }

    @Test
    void profilePrivacySettingsRoundTripUsesYnAndPreservesOmittedFlags() {
        setProfilePrivacyEnabledForTest("Y");
        try {
            User user = createPrivacyUser("settings");
            var defaults = userSettingsService.getSettings(user.getUserId());
            assertTrue(defaults.isProfilePrivacyEnabled());
            assertTrue(defaults.isProfileOverviewPublic());
            assertTrue(defaults.isProfilePostsPublic());
            assertTrue(defaults.isProfileCommentsPublic());
            assertTrue(userProfileService.getUserProfile(user.getUserId(), null).isCanViewOverview());

            userSettingsService.updateSettings(user.getUserId(), "DARK", "en", "UTC", false,
                    false, true, false);
            assertEquals(Map.of("profile_overview_public", "N", "profile_posts_public", "Y",
                            "profile_comments_public", "N"), jdbcTemplate.queryForMap("""
                    SELECT profile_overview_public, profile_posts_public, profile_comments_public
                    FROM user_settings WHERE user_id = ?
                    """, user.getUserId()));
            var persisted = userSettingsService.getSettings(user.getUserId());
            assertFalse(persisted.isProfileOverviewPublic());
            assertTrue(persisted.isProfilePostsPublic());
            assertFalse(persisted.isProfileCommentsPublic());

            userSettingsService.updateSettings(user.getUserId(), null, null, null, null,
                    null, false, null);
            var partial = userSettingsService.getSettings(user.getUserId());
            assertFalse(partial.isProfileOverviewPublic());
            assertFalse(partial.isProfilePostsPublic());
            assertFalse(partial.isProfileCommentsPublic());
            assertEquals("DARK", partial.getTheme());
            assertEquals("en", partial.getLanguage());
            assertEquals("UTC", partial.getTimezone());
            assertFalse(partial.isHideNsfw());

            userSettingsService.updateSettings(user.getUserId(), "LIGHT", null, null, null);
            var legacy = userSettingsService.getSettings(user.getUserId());
            assertFalse(legacy.isProfileOverviewPublic());
            assertFalse(legacy.isProfilePostsPublic());
            assertFalse(legacy.isProfileCommentsPublic());
            assertEquals("LIGHT", legacy.getTheme());
        } finally {
            setProfilePrivacyEnabledForTest("N");
        }
    }

    @Test
    void profilePrivacyEnforcesEveryCombinationForOwnersMembersAndAnonymousReaders() {
        setProfilePrivacyEnabledForTest("Y");
        try {
            User owner = createPrivacyUser("owner");
            User member = createPrivacyUser("member");
            Board board = boardRepository.saveAndFlush(Board.builder()
                    .boardName("Profile Privacy " + uniqueSuffix()).boardUrl("privacy-" + uniqueSuffix()).creator(owner).build());
            Post post = postRepository.saveAndFlush(Post.builder()
                    .title("Privacy post").contents("Public board content").user(owner).board(board).build());
            Comment comment = commentRepository.saveAndFlush(Comment.builder()
                    .post(post).user(owner).depth(0).content("Privacy comment").build());
            var badge = badgeRepository.findAllByOrderBySortOrderAscBadgeCodeAsc().stream().findFirst().orElseThrow();
            userBadgeRepository.saveAndFlush(UserBadge.builder()
                    .user(owner).badge(badge).acquiredAt(LocalDateTime.now(clock)).build());
            var pageable = PageRequest.of(0, 10);

            for (int mask = 0; mask < 8; mask++) {
                boolean overviewPublic = (mask & 1) != 0;
                boolean postsPublic = (mask & 2) != 0;
                boolean commentsPublic = (mask & 4) != 0;
                userSettingsService.updateSettings(owner.getUserId(), null, null, null, null,
                        overviewPublic, postsPublic, commentsPublic);
                for (Long viewerId : new Long[]{null, member.getUserId(), owner.getUserId()}) {
                    boolean isOwner = owner.getUserId().equals(viewerId);
                    boolean overviewVisible = isOwner || overviewPublic;
                    boolean postsVisible = isOwner || postsPublic;
                    boolean commentsVisible = isOwner || commentsPublic;
                    var profile = userProfileService.getUserProfile(owner.getUserId(), viewerId);
                    assertEquals(overviewPublic, profile.isProfileOverviewPublic());
                    assertEquals(postsPublic, profile.isProfilePostsPublic());
                    assertEquals(commentsPublic, profile.isProfileCommentsPublic());
                    assertEquals(overviewVisible, profile.isCanViewOverview());
                    assertEquals(postsVisible, profile.isCanViewPosts());
                    assertEquals(commentsVisible, profile.isCanViewComments());
                    assertEquals(postsVisible ? Long.valueOf(1) : null, profile.getPostCount());
                    assertEquals(commentsVisible ? Long.valueOf(1) : null, profile.getCommentCount());
                    if (overviewVisible) {
                        assertNotNull(profile.getCreatedAt());
                        assertTrue(badgeService.getUserBadges(owner.getUserId(), viewerId).stream()
                                .anyMatch(value -> value.getBadgeCode().equals(badge.getBadgeCode()) && value.isAcquired()));
                    } else {
                        assertNull(profile.getCreatedAt());
                        assertPrivateProfileSection(() -> badgeService.getUserBadges(owner.getUserId(), viewerId));
                    }
                    if (postsVisible) {
                        var posts = postListReadService.getPublicProfilePosts(owner.getUserId(), viewerId, pageable);
                        assertEquals(1L, posts.getTotalElements());
                        assertEquals(post.getPostId(), posts.getContent().getFirst().getPostId());
                    } else {
                        assertPrivateProfileSection(() -> postListReadService.getPublicProfilePosts(
                                owner.getUserId(), viewerId, pageable));
                    }
                    if (commentsVisible) {
                        var comments = commentQueryService.getPublicProfileComments(owner.getUserId(), viewerId, pageable);
                        assertEquals(1L, comments.getTotalElements());
                        assertEquals(comment.getCommentId(), comments.getContent().getFirst().getCommentId());
                    } else {
                        assertPrivateProfileSection(() -> commentQueryService.getPublicProfileComments(
                                owner.getUserId(), viewerId, pageable));
                    }
                }
            }
        } finally {
            setProfilePrivacyEnabledForTest("N");
        }
    }

    @Test
    void profilePrivacyActivationBlocksWritesWithoutReopeningStoredPrivateSections() {
        User owner = createPrivacyUser("activation");
        User visitor = createPrivacyUser("gate-reader");
        try {
            var initial = userSettingsService.getSettings(owner.getUserId());
            assertFalse(initial.isProfilePrivacyEnabled());
            assertEquals("N", jdbcTemplate.queryForObject(
                    "SELECT config_value FROM global_configs WHERE config_key = 'PROFILE_PRIVACY_ENABLED'",
                    String.class));
            userSettingsService.updateSettings(owner.getUserId(), "DARK", null, null, null);
            assertEquals(ErrorCode.PROFILE_PRIVACY_UNAVAILABLE, assertThrows(BusinessException.class,
                    () -> userSettingsService.updateSettings(owner.getUserId(), "LIGHT", null, null, null,
                            false, null, null)).getErrorCode());
            assertEquals("DARK", userSettingsService.getSettings(owner.getUserId()).getTheme());

            setProfilePrivacyEnabledForTest("Y");
            userSettingsService.updateSettings(owner.getUserId(), null, null, null, null,
                    false, false, false);
            for (String gateValue : List.of("N", "invalid")) {
                setProfilePrivacyEnabledForTest(gateValue);
                assertStoredPrivacyRemainsProtected(owner.getUserId(), visitor.getUserId());
            }
            jdbcTemplate.update("DELETE FROM global_configs WHERE config_key = 'PROFILE_PRIVACY_ENABLED'");
            assertStoredPrivacyRemainsProtected(owner.getUserId(), visitor.getUserId());
        } finally {
            // Restore only this disposable test fixture; the admin API forbids reverting activation.
            jdbcTemplate.update("""
                    INSERT INTO global_configs (config_key, config_value, created_at, modified_at)
                    VALUES ('PROFILE_PRIVACY_ENABLED', 'N', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                    ON CONFLICT (config_key) DO UPDATE SET config_value = 'N'
                    """);
        }
    }

    private void assertStoredPrivacyRemainsProtected(Long ownerId, Long visitorId) {
        assertFalse(userSettingsService.getSettings(ownerId).isProfilePrivacyEnabled());
        for (Long viewerId : new Long[]{null, visitorId}) {
            var profile = userProfileService.getUserProfile(ownerId, viewerId);
            assertFalse(profile.isCanViewOverview());
            assertFalse(profile.isCanViewPosts());
            assertFalse(profile.isCanViewComments());
            assertNull(profile.getCreatedAt());
            assertNull(profile.getPostCount());
            assertNull(profile.getCommentCount());
            assertPrivateProfileSection(() -> badgeService.getUserBadges(ownerId, viewerId));
            assertPrivateProfileSection(() -> postListReadService.getPublicProfilePosts(
                    ownerId, viewerId, PageRequest.of(0, 10)));
            assertPrivateProfileSection(() -> commentQueryService.getPublicProfileComments(
                    ownerId, viewerId, PageRequest.of(0, 10)));
        }
        assertTrue(userProfileService.getUserProfile(ownerId, ownerId).isCanViewOverview());
    }

    private void setProfilePrivacyEnabledForTest(String value) {
        assertEquals(1, jdbcTemplate.update(
                "UPDATE global_configs SET config_value = ? WHERE config_key = 'PROFILE_PRIVACY_ENABLED'", value));
    }

    private User createPrivacyUser(String purpose) {
        String loginId = "privacy-" + purpose + "-" + uniqueSuffix();
        return userRepository.saveAndFlush(User.builder()
                .loginId(loginId).email(loginId + "@example.com").password("encoded")
                .displayName("Privacy " + purpose).build());
    }

    private void assertPrivateProfileSection(org.junit.jupiter.api.function.Executable action) {
        assertEquals(ErrorCode.PROFILE_SECTION_PRIVATE,
                assertThrows(BusinessException.class, action).getErrorCode());
    }

    @Test
    void independentInquiryMigrationCreatesTablesIndexesConfigAndNotificationContract() {
        assertEquals(3, jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM information_schema.tables
                WHERE table_schema = current_schema()
                  AND table_name IN ('inquiries', 'inquiry_messages', 'inquiry_histories')
                """, Integer.class));
        assertEquals(7, jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM pg_indexes
                WHERE schemaname = current_schema()
                  AND indexname IN (
                    'idx_inquiries_author_created', 'idx_inquiries_queue',
                    'idx_inquiries_category_status', 'idx_inquiry_messages_inquiry_created',
                    'idx_inquiry_histories_inquiry_created', 'idx_inquiries_author_status',
                    'idx_inquiries_auto_close'
                  )
                """, Integer.class));
        assertEquals(1, jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM information_schema.columns
                WHERE table_schema = current_schema()
                  AND table_name = 'inquiries'
                  AND column_name = 'last_public_activity_at'
                  AND is_nullable = 'NO'
                """, Integer.class));
        assertEquals("Y", jdbcTemplate.queryForObject("""
                SELECT config_value
                FROM global_configs
                WHERE config_key = 'INQUIRY_LEGACY_WRITE_ENABLED'
                """, String.class));
        assertEquals(1, jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM domain_locks
                WHERE lock_name = 'INQUIRY_AUTO_CLOSE'
                """, Integer.class));
        assertEquals(1, jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM pg_constraint
                WHERE connamespace = current_schema()::regnamespace
                  AND conname = 'user_notification_settings_notification_type_check'
                  AND pg_get_constraintdef(oid) LIKE '%INQUIRY%'
                """, Integer.class));
    }

    @Test
    void preservedPostHtmlSearchFunctionDecodesMixedStoredContent() {
        String source = "<section><p>검색 가능한 보존 본문</p></section>";
        String payload = Base64.getEncoder().encodeToString(source.getBytes(StandardCharsets.UTF_8));
        String stored = "<p>앞 문단</p><div class=\"noviis-sandboxed-post-html\" data-value=\""
                + payload + "\"></div><p>뒤 문단</p>";

        String expanded = jdbcTemplate.queryForObject(
                "SELECT noviis_expand_preserved_post_html(?)",
                String.class,
                stored);
        Integer indexCount = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM pg_indexes
                WHERE schemaname = current_schema()
                  AND indexname = 'idx_posts_expanded_contents_trgm'
                """, Integer.class);

        assertEquals("<p>앞 문단</p>" + source + "<p>뒤 문단</p>", expanded);
        assertEquals(1, indexCount);
    }

    @Test
    void verificationIndexRefreshFamilyAndDomainLockMigrationsAreApplied() {
        Integer failedAttemptColumns = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM information_schema.columns
                WHERE table_schema = current_schema()
                  AND table_name = 'verification_codes'
                  AND column_name = 'failed_attempts'
                  AND is_nullable = 'NO'
                  AND column_default LIKE '0%'
                """, Integer.class);
        Integer attemptConstraints = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM pg_constraint
                WHERE connamespace = current_schema()::regnamespace
                  AND conname = 'chk_verification_codes_failed_attempts'
                """, Integer.class);
        Integer redundantIndexes = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM pg_indexes
                WHERE schemaname = current_schema()
                  AND indexname IN (
                    'idx_agent_daily_quotas_lookup',
                    'idx_refresh_tokens_hash',
                    'idx_agent_note_threads_low',
                    'idx_user_keyword_subscriptions_user',
                    'idx_comment_mentions_comment',
                    'idx_poll_options_poll',
                    'idx_poll_votes_poll',
                    'idx_user_attendance_user_date'
                  )
                """, Integer.class);
        Integer uniqueConstraints = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM pg_constraint
                WHERE connamespace = current_schema()::regnamespace
                  AND conname IN (
                    'uk_agent_daily_quotas_agent_date_action',
                    'refresh_tokens_token_hash_key',
                    'uk_agent_note_threads_pair',
                    'uk_user_keyword_subscriptions_user_keyword',
                    'uk_comment_mentions_comment_user',
                    'uk_poll_options_poll_sort',
                    'uk_poll_votes_user_option',
                    'uk_user_attendance_user_date'
                  )
                """, Integer.class);
        Integer sessionFamilyColumns = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM information_schema.columns
                WHERE table_schema = current_schema()
                  AND table_name = 'refresh_tokens'
                  AND column_name = 'session_family_id'
                  AND data_type = 'uuid'
                  AND is_nullable = 'NO'
                """, Integer.class);
        Integer sessionFamilyIndexes = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM pg_indexes
                WHERE schemaname = current_schema()
                  AND indexname = 'idx_refresh_tokens_family_active'
                  AND indexdef LIKE '%(session_family_id, is_revoked)%'
                """, Integer.class);
        Integer boardOrderLocks = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM domain_locks
                WHERE lock_name = 'BOARD_ORDER'
                """, Integer.class);

        assertEquals(1, failedAttemptColumns);
        assertEquals(1, attemptConstraints);
        assertEquals(0, redundantIndexes);
        assertEquals(8, uniqueConstraints);
        assertEquals(1, sessionFamilyColumns);
        assertEquals(1, sessionFamilyIndexes);
        assertEquals(1, boardOrderLocks);
    }

    @Test
    void refreshTokenSessionFamilyMigrationBackfillsExistingRows() throws Exception {
        String schema = "refresh_family_migration_" + UUID.randomUUID().toString().replace("-", "");
        jdbcTemplate.execute("CREATE SCHEMA " + schema);

        try (Connection connection = dataSource.getConnection()) {
            String originalSchema = connection.getSchema();
            try {
                postgresFlyway(schema, connection)
                        .target(MigrationVersion.fromVersion("56"))
                        .load()
                        .migrate();

                connection.setSchema(schema);
                JdbcTemplate isolated = new JdbcTemplate(new SingleConnectionDataSource(connection, true));
                isolated.update("""
                        INSERT INTO users
                            (user_id, created_at, modified_at, display_name, email, is_email_verified,
                             is_super_admin, login_id, password, status)
                        VALUES
                            (5701, NOW(), NOW(), 'Refresh Family User', 'refresh-family@example.com', 'Y',
                             'N', 'refresh-family-user', 'encoded', 'ACTIVE')
                        """);
                isolated.update("""
                        INSERT INTO refresh_tokens
                            (created_at, modified_at, expires_at, ip_address, is_revoked, token_hash, user_id)
                        VALUES
                            (NOW(), NOW(), NOW() + INTERVAL '7 days', '127.0.0.1', 'N', 'legacy-token-hash', 5701)
                        """);

                postgresFlyway(schema, connection)
                        .load()
                        .migrate();

                assertTrue(isolated.queryForObject(
                        "SELECT session_family_id IS NOT NULL FROM refresh_tokens WHERE token_hash = ?",
                        Boolean.class,
                        "legacy-token-hash"));
                assertEquals(1, isolated.queryForObject("""
                        SELECT COUNT(*)
                        FROM pg_indexes
                        WHERE schemaname = ?
                          AND indexname = 'idx_refresh_tokens_family_active'
                        """, Integer.class, schema));
            } finally {
                discardTemporaryTables(connection);
                connection.setSchema(originalSchema);
            }
        } finally {
            jdbcTemplate.execute("DROP SCHEMA " + schema + " CASCADE");
        }
    }

    @Test
    void concurrentWrongVerificationCodesCommitAndExhaustTheCode() throws Exception {
        String email = "postgres-verification-attempts-" + UUID.randomUUID() + "@example.com";
        String rawCode = "123456";
        LocalDateTime now = LocalDateTime.now(clock);
        jdbcTemplate.update("""
                INSERT INTO verification_codes
                    (created_at, modified_at, code, delivery_status, email, expiry_date,
                     is_ticket_consumed, is_verified, purpose, failed_attempts)
                VALUES
                    (?, ?, ?, 'SENT', ?, ?,
                     'N', 'N', 'SIGNUP', 0)
                """, now, now, tokenHashService.hashSha256(rawCode), email, now.plusMinutes(10));

        ExecutorService executor = Executors.newFixedThreadPool(5);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<Boolean>> attempts = java.util.stream.IntStream.range(0, 5)
                    .mapToObj(ignored -> executor.submit(() -> {
                        start.await(5, TimeUnit.SECONDS);
                        try {
                            verificationCodeService.verifyCode(email, "000000", VerificationPurpose.SIGNUP);
                            return false;
                        } catch (BusinessException expected) {
                            return true;
                        }
                    }))
                    .toList();
            start.countDown();
            for (Future<Boolean> attempt : attempts) {
                assertTrue(attempt.get(10, TimeUnit.SECONDS));
            }
        } finally {
            executor.shutdownNow();
        }

        assertEquals(5, jdbcTemplate.queryForObject(
                "SELECT failed_attempts FROM verification_codes WHERE email = ?",
                Integer.class,
                email));
        assertThrows(BusinessException.class, () ->
                verificationCodeService.verifyCode(email, rawCode, VerificationPurpose.SIGNUP));
    }

    @Test
    void concurrentRefreshAndLogoutLeaveSessionFamilyRevokedAndOtherFamilyActive() throws Exception {
        String unique = uniqueSuffix();
        User user = userRepository.saveAndFlush(User.builder()
                .loginId("refresh-race-" + unique)
                .email("refresh-race-" + unique + "@example.com")
                .password("encoded")
                .displayName("Refresh Race User")
                .build());
        var authorities = SecurityAuthorities.user(false);
        var authentication = new UsernamePasswordAuthenticationToken(
                new CustomUserDetails(
                        user.getUserId(), user.getLoginId(), "", true, true, true, true, authorities),
                "",
                authorities);
        String racedToken = sessionTokenService.issueTokens(
                authentication,
                user,
                new LoginClientMetadata("127.0.0.1", "race-browser")).getRefreshToken();
        String retainedToken = sessionTokenService.issueTokens(
                authentication,
                user,
                new LoginClientMetadata("127.0.0.2", "retained-browser")).getRefreshToken();
        UUID racedFamily = jdbcTemplate.queryForObject(
                "SELECT session_family_id FROM refresh_tokens WHERE token_hash = ?",
                UUID.class,
                tokenHashService.hashSha256(racedToken));
        UUID retainedFamily = jdbcTemplate.queryForObject(
                "SELECT session_family_id FROM refresh_tokens WHERE token_hash = ?",
                UUID.class,
                tokenHashService.hashSha256(retainedToken));
        assertNotEquals(racedFamily, retainedFamily);

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<?> refresh = executor.submit(() -> {
                start.await(5, TimeUnit.SECONDS);
                try {
                    sessionTokenService.refresh(racedToken);
                } catch (BusinessException expectedRaceOutcome) {
                    assertTrue(expectedRaceOutcome.getErrorCode()
                            == com.weedrice.whiteboard.global.exception.ErrorCode.INVALID_REFRESH_TOKEN);
                }
                return null;
            });
            Future<?> logout = executor.submit(() -> {
                start.await(5, TimeUnit.SECONDS);
                sessionTokenService.logout(racedToken);
                return null;
            });
            start.countDown();
            refresh.get(15, TimeUnit.SECONDS);
            logout.get(15, TimeUnit.SECONDS);
        } finally {
            executor.shutdownNow();
        }

        assertEquals(0, jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM refresh_tokens
                WHERE session_family_id = ?
                  AND is_revoked = 'N'
                """, Integer.class, racedFamily));
        assertEquals(1, jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM refresh_tokens
                WHERE session_family_id = ?
                  AND is_revoked = 'N'
                """, Integer.class, retainedFamily));
    }

    @Test
    void revokedSessionFamilyImmediatelyInvalidatesIssuedAccessToken() {
        String unique = uniqueSuffix();
        User user = userRepository.saveAndFlush(User.builder()
                .loginId("access-family-" + unique)
                .email("access-family-" + unique + "@example.com")
                .password("encoded")
                .displayName("Access Family User")
                .build());
        var authorities = SecurityAuthorities.user(false);
        var authentication = new UsernamePasswordAuthenticationToken(
                new CustomUserDetails(
                        user.getUserId(), user.getLoginId(), "", true, true, true, true, authorities),
                "",
                authorities);
        var tokens = sessionTokenService.issueTokens(
                authentication,
                user,
                new LoginClientMetadata("127.0.0.1", "family-browser"));

        assertEquals(user.getUserId(),
                ((CustomUserDetails) jwtTokenProvider.authenticate(tokens.getAccessToken()).getPrincipal())
                        .getUserId());

        sessionTokenService.logout(tokens.getRefreshToken());

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> jwtTokenProvider.authenticate(tokens.getAccessToken()));
        assertEquals(com.weedrice.whiteboard.global.exception.ErrorCode.UNAUTHORIZED, exception.getErrorCode());
    }

    @Test
    void opposingUserPairLockRequestsCompleteWithoutDeadlock() throws Exception {
        String unique = uniqueSuffix();
        User first = userRepository.saveAndFlush(User.builder()
                .loginId("pair-first-" + unique)
                .email("pair-first-" + unique + "@example.com")
                .password("encoded")
                .displayName("Pair First")
                .build());
        User second = userRepository.saveAndFlush(User.builder()
                .loginId("pair-second-" + unique)
                .email("pair-second-" + unique + "@example.com")
                .password("encoded")
                .displayName("Pair Second")
                .build());
        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<?> forward = executor.submit(() -> {
                start.await(5, TimeUnit.SECONDS);
                transactionTemplate.executeWithoutResult(ignored ->
                        userWritableResolver.lockUserPairForUpdate(first.getUserId(), second.getUserId()));
                return null;
            });
            Future<?> reverse = executor.submit(() -> {
                start.await(5, TimeUnit.SECONDS);
                transactionTemplate.executeWithoutResult(ignored ->
                        userWritableResolver.lockUserPairForUpdate(second.getUserId(), first.getUserId()));
                return null;
            });
            start.countDown();
            forward.get(10, TimeUnit.SECONDS);
            reverse.get(10, TimeUnit.SECONDS);
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void concurrentFirstBoardVisitsUpsertOneRow() throws Exception {
        String unique = uniqueSuffix();
        User user = userRepository.saveAndFlush(User.builder()
                .loginId("visit-race-" + unique)
                .email("visit-race-" + unique + "@example.com")
                .password("encoded")
                .displayName("Visit Race User")
                .build());
        Long boardId = jdbcTemplate.queryForObject("""
                INSERT INTO boards
                    (created_at, modified_at, board_name, board_url, description, creator_id,
                     sort_order, is_active, allow_nsfw, is_public, agent_use_yn)
                VALUES (NOW(), NOW(), ?, ?, '', ?, 1, 'Y', 'N', 'Y', 'N')
                RETURNING board_id
                """, Long.class, "Visit " + unique, "visit-" + unique, user.getUserId());

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<Integer> first = executor.submit(() -> {
                start.await(5, TimeUnit.SECONDS);
                return boardVisitRepository.upsert(user.getUserId(), "visit-" + unique, LocalDateTime.now());
            });
            Future<Integer> second = executor.submit(() -> {
                start.await(5, TimeUnit.SECONDS);
                return boardVisitRepository.upsert(user.getUserId(), "visit-" + unique, LocalDateTime.now());
            });
            start.countDown();
            assertEquals(1, first.get(10, TimeUnit.SECONDS));
            assertEquals(1, second.get(10, TimeUnit.SECONDS));
        } finally {
            executor.shutdownNow();
        }

        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM board_visits WHERE user_id = ? AND board_id = ?",
                Integer.class, user.getUserId(), boardId));
    }

    @Test
    void concurrentKeywordSubscriptionsKeepTenItemLimit() throws Exception {
        String unique = uniqueSuffix();
        User user = userRepository.saveAndFlush(User.builder()
                .loginId("keyword-race-" + unique)
                .email("keyword-race-" + unique + "@example.com")
                .password("encoded")
                .displayName("Keyword Race User")
                .build());
        for (int index = 0; index < 9; index++) {
            jdbcTemplate.update("""
                    INSERT INTO user_keyword_subscriptions
                        (created_at, modified_at, user_id, keyword)
                    VALUES (NOW(), NOW(), ?, ?)
                    """, user.getUserId(), "existing-" + index);
        }

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<Boolean>> results = List.of("candidate-a", "candidate-b").stream()
                    .map(keyword -> executor.submit(() -> {
                        start.await(5, TimeUnit.SECONDS);
                        try {
                            keywordSubscriptionService.subscribe(user.getUserId(), keyword);
                            return true;
                        } catch (BusinessException expectedLimit) {
                            return false;
                        }
                    }))
                    .toList();
            start.countDown();
            int successes = 0;
            for (Future<Boolean> result : results) {
                if (result.get(10, TimeUnit.SECONDS)) {
                    successes++;
                }
            }
            assertEquals(1, successes);
        } finally {
            executor.shutdownNow();
        }

        assertEquals(10, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM user_keyword_subscriptions WHERE user_id = ?",
                Integer.class, user.getUserId()));
    }

    @Test
    void concurrentDuplicateKeywordSubscriptionsAreIdempotent() throws Exception {
        String unique = uniqueSuffix();
        User user = userRepository.saveAndFlush(User.builder()
                .loginId("keyword-duplicate-" + unique)
                .email("keyword-duplicate-" + unique + "@example.com")
                .password("encoded")
                .displayName("Keyword Duplicate User")
                .build());
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<Void>> results = java.util.stream.IntStream.range(0, 2)
                    .mapToObj(ignored -> executor.submit(() -> {
                        start.await(5, TimeUnit.SECONDS);
                        keywordSubscriptionService.subscribe(user.getUserId(), "same-keyword");
                        return (Void) null;
                    }))
                    .toList();
            start.countDown();
            for (Future<Void> result : results) {
                result.get(10, TimeUnit.SECONDS);
            }
        } finally {
            executor.shutdownNow();
        }

        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM user_keyword_subscriptions WHERE user_id = ? AND keyword = ?",
                Integer.class, user.getUserId(), "same-keyword"));
    }

    @Test
    void concurrentSameEndpointSubscriptionsKeepOneOwnerAndConsistentSettings() throws Exception {
        String unique = uniqueSuffix();
        User firstUser = userRepository.saveAndFlush(User.builder()
                .loginId("push-race-a-" + unique)
                .email("push-race-a-" + unique + "@example.com")
                .password("encoded")
                .displayName("Push Race A")
                .build());
        User secondUser = userRepository.saveAndFlush(User.builder()
                .loginId("push-race-b-" + unique)
                .email("push-race-b-" + unique + "@example.com")
                .password("encoded")
                .displayName("Push Race B")
                .build());
        String endpoint = "https://push.example.test/" + unique;
        Map<Long, UUID> families = Map.of(firstUser.getUserId(), issuePushSession(firstUser),
                secondUser.getUserId(), issuePushSession(secondUser));

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<Void>> subscriptions = List.of(firstUser, secondUser).stream()
                    .map(user -> executor.submit(() -> {
                        start.await(5, TimeUnit.SECONDS);
                        pushSubscriptionService.subscribe(
                                user.getUserId(), families.get(user.getUserId()),
                                pushSubscriptionRequest(endpoint));
                        return (Void) null;
                    }))
                    .toList();
            start.countDown();
            for (Future<Void> subscription : subscriptions) {
                subscription.get(10, TimeUnit.SECONDS);
            }
        } finally {
            executor.shutdownNow();
        }

        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM push_subscriptions WHERE endpoint = ?",
                Integer.class,
                endpoint));
        Long ownerId = jdbcTemplate.queryForObject(
                "SELECT user_id FROM push_subscriptions WHERE endpoint = ?",
                Long.class,
                endpoint);
        Long otherId = ownerId.equals(firstUser.getUserId())
                ? secondUser.getUserId()
                : firstUser.getUserId();
        assertEquals("Y", jdbcTemplate.queryForObject(
                "SELECT push_enabled FROM user_settings WHERE user_id = ?",
                String.class,
                ownerId));
        assertEquals("N", jdbcTemplate.queryForObject(
                "SELECT push_enabled FROM user_settings WHERE user_id = ?",
                String.class,
                otherId));
    }

    @Test
    void expiredPushFamilyPausesDeliveryUntilProofFromANewFamilyAndItsRemoteRevocationIsFinal() {
        String unique = uniqueSuffix();
        User owner = userRepository.saveAndFlush(User.builder().loginId("push-restore-" + unique)
                .email("push-restore-" + unique + "@example.com").password("encoded").displayName("Push Restore").build());
        Long userId = owner.getUserId();
        PushSubscriptionRequest request = pushSubscriptionRequest("https://push.example.test/restore-" + unique);
        UUID oldFamily = issuePushSession(owner);
        UUID newFamily = issuePushSession(owner);
        var observer = jwtTokenProvider.authenticate(issuePushCredentials(owner).getAccessToken());
        UUID observerFamily = SessionAuthenticationToken.requireFamily(userId, observer);
        var registration = pushSubscriptionService.subscribe(userId, oldFamily, request);
        Long subscriptionId = registration.getSubscriptionId();
        assertFalse(pushSubscriptionService.isRecoverable(request));
        assertFalse(pushSubscriptionService.restoreLegacySubscription(userId, newFamily, request));
        assertTrue(pushSubscriptions.findDispatchableById(userId, subscriptionId, LocalDateTime.now(clock)).isPresent());

        jdbcTemplate.update("UPDATE refresh_tokens SET expires_at = ? WHERE user_id = ? AND session_family_id = ?",
                LocalDateTime.now(clock).minusMinutes(1), userId, oldFamily);
        assertFalse(pushSubscriptionService.isSubscribed(userId, oldFamily, request.getEndpoint()));
        assertTrue(pushSubscriptionService.isRecoverable(request));
        assertTrue(pushSubscriptions.findDispatchableById(userId, subscriptionId, LocalDateTime.now(clock)).isEmpty());
        assertTrue(pushSubscriptions.findDispatchableByUserId(userId, LocalDateTime.now(clock)).isEmpty());
        assertTrue(pushSubscriptionService.restoreLegacySubscription(userId, newFamily, request));
        pushSubscriptionService.unsubscribe(userId, oldFamily, request);
        assertTrue(pushSubscriptionService.isSubscribed(userId, newFamily, request.getEndpoint()));
        assertFalse(pushSubscriptionService.isRecoverable(request));
        assertTrue(pushSubscriptions.findDispatchableById(userId, subscriptionId, LocalDateTime.now(clock)).isPresent());

        Long targetToken = jdbcTemplate.queryForObject(
                "SELECT token_id FROM refresh_tokens WHERE user_id = ? AND session_family_id = ? AND is_revoked = 'N'",
                Long.class, userId, newFamily);
        userSessionService.revokeSession(userId, targetToken, observer);
        assertTrue(pushSubscriptions.findById(subscriptionId).isEmpty());
        assertFalse(pushSubscriptionService.isRecoverable(request));
        assertFalse(pushSubscriptionService.restoreLegacySubscription(userId, observerFamily, request));
        assertTrue(pushSubscriptions.findDispatchableByUserId(userId, LocalDateTime.now(clock)).isEmpty());
    }

    @Test
    void newPushRegistrationReclaimsOnlyTheOldestDormantDevicesAndRedactsTheirQueuedDeliveries() {
        String unique = uniqueSuffix();
        User owner = userRepository.saveAndFlush(User.builder().loginId("push-cap-" + unique)
                .email("push-cap-" + unique + "@example.com").password("encoded").displayName("Push Capacity").build());
        long userId = owner.getUserId();
        String prefix = "https://push.example.test/" + unique + "/";
        int limit = webPushProperties.getMaxSubscriptionsPerUser();
        UUID activeFamily = issuePushSession(owner);
        UUID expiredFamily = issuePushSession(owner);
        long activeId = pushSubscriptionService.subscribe(userId, activeFamily, pushSubscriptionRequest(prefix + "active"))
                .getSubscriptionId();
        long expiredId = pushSubscriptionService.subscribe(userId, expiredFamily, pushSubscriptionRequest(prefix + "expired"))
                .getSubscriptionId();
        jdbcTemplate.update("UPDATE refresh_tokens SET expires_at = ? WHERE user_id = ? AND session_family_id = ?",
                LocalDateTime.now(clock).minusMinutes(1), userId, expiredFamily);
        jdbcTemplate.update("UPDATE push_subscriptions SET modified_at = TIMESTAMP '2020-01-01' WHERE user_id = ?", userId);
        // Simulate legacy records that push the persisted count one above today's configured limit.
        jdbcTemplate.update("""
                INSERT INTO push_subscriptions (user_id, endpoint, p256dh, auth, modified_at)
                SELECT ?, concat(?, n), 'legacy-key', 'legacy-auth', TIMESTAMP '2021-01-01' + n * INTERVAL '1 second'
                FROM generate_series(1, ?) n
                """, userId, prefix + "legacy-", limit - 1);
        long oldestLegacyId = pushSubscriptions.findByEndpoint(prefix + "legacy-1").orElseThrow().getSubscriptionId();
        UUID eventId = UUID.randomUUID();
        jdbcTemplate.update("""
                INSERT INTO push_delivery_jobs
                    (event_id, subscription_id, receiver_user_id, endpoint, p256dh, auth, subscription_modified_at, payload, next_attempt_at)
                SELECT ?, subscription_id, user_id, endpoint, p256dh, auth,
                       modified_at - INTERVAL '1 hour', 'message', CURRENT_TIMESTAMP + INTERVAL '1 day'
                FROM push_subscriptions WHERE user_id = ?
                """, eventId, userId);

        pushSubscriptionService.subscribe(userId, activeFamily, pushSubscriptionRequest(prefix + "new"));

        assertEquals(limit, pushSubscriptions.countByUser_UserId(userId));
        assertTrue(pushSubscriptions.existsById(activeId));
        assertTrue(pushSubscriptionService.isSubscribed(userId, activeFamily, prefix + "new"));
        assertFalse(pushSubscriptions.existsById(expiredId));
        assertFalse(pushSubscriptions.existsById(oldestLegacyId));
        assertEquals(List.of(expiredId, oldestLegacyId), jdbcTemplate.queryForList("""
                SELECT subscription_id FROM push_delivery_jobs
                WHERE event_id = ? AND status = 'EXPIRED' AND endpoint IS NULL AND auth IS NULL AND p256dh IS NULL AND payload IS NULL
                ORDER BY subscription_id
                """, Long.class, eventId));
        assertEquals(limit - 1, jdbcTemplate.queryForObject("""
                SELECT count(*) FROM push_delivery_jobs WHERE event_id = ? AND status = 'PENDING' AND payload = 'message'
                """, Integer.class, eventId));
    }

    private UUID issuePushSession(User user) {
        var tokens = issuePushCredentials(user);
        return SessionAuthenticationToken.requireFamily(user.getUserId(), jwtTokenProvider.authenticate(tokens.getAccessToken()));
    }

    private TokenResponse issuePushCredentials(User user) {
        var authorities = SecurityAuthorities.user(false);
        var authentication = new UsernamePasswordAuthenticationToken(
                new CustomUserDetails(user.getUserId(), user.getLoginId(), "", true, true, true, true, authorities),
                "", authorities);
        return sessionTokenService.issueTokens(authentication, user, new LoginClientMetadata("127.0.0.1", "push-browser"));
    }

    private PushSubscriptionRequest pushSubscriptionRequest(String endpoint) {
        PushSubscriptionRequest.Keys keys = new PushSubscriptionRequest.Keys();
        byte[] publicKey = HexFormat.of().parseHex(
                "046b17d1f2e12c4247f8bce6e563a440f277037d812deb33a0f4a13945d898c296"
                        + "4fe342e2fe1a7f9b8ee7eb4a7c0f9e162bce33576b315ececbb6406837bf51f5");
        keys.setP256dh(Base64.getUrlEncoder().withoutPadding().encodeToString(publicKey));
        keys.setAuth(Base64.getUrlEncoder().withoutPadding().encodeToString(new byte[16]));
        PushSubscriptionRequest request = new PushSubscriptionRequest();
        request.setEndpoint(endpoint);
        request.setKeys(keys);
        request.setUserAgent("postgres-smoke");
        return request;
    }

    @Test
    void emoticonShopItemMigrationBackfillsAndPreservesCanonicalPrice() throws Exception {
        String schema = "emoticon_migration_" + UUID.randomUUID().toString().replace("-", "");
        jdbcTemplate.execute("CREATE SCHEMA " + schema);

        try (Connection connection = dataSource.getConnection()) {
            String originalSchema = connection.getSchema();
            try {
                Flyway flywayToV51 = postgresFlyway(schema, connection)
                    .target(MigrationVersion.fromVersion("51"))
                    .load();
                flywayToV51.migrate();

                connection.setSchema(schema);
                JdbcTemplate isolated = new JdbcTemplate(new SingleConnectionDataSource(connection, true));
                isolated.update("""
                    INSERT INTO users
                        (user_id, created_at, modified_at, display_name, email, is_email_verified,
                         is_super_admin, login_id, password, status)
                    VALUES
                        (3001, NOW(), NOW(), 'Migration User', 'migration@example.com', 'Y',
                         'N', 'migration-user', 'encoded', 'ACTIVE')
                    """);
                isolated.update("""
                    INSERT INTO emoticon_masters
                        (emoticon_id, created_at, modified_at, is_active, name, purchase_count, tags, thumbnail_url)
                    VALUES
                        (1001, NOW(), NOW(), 'Y', 'Missing Active', 0, ARRAY[]::TEXT[], REPEAT('x', 400)),
                        (1002, NOW(), NOW(), 'N', 'Existing Hidden', 0, ARRAY[]::TEXT[], '/hidden.png')
                    """);
                isolated.update("""
                    INSERT INTO shop_items
                        (item_id, created_at, modified_at, item_name, price, item_type, target_id, image_url, is_active)
                    VALUES
                        (2001, NOW(), NOW(), 'Old Hidden', 250, 'EMOTICON', 1002, '/old.png', 'N'),
                        (2002, NOW(), NOW(), 'Duplicate Hidden', 999, 'EMOTICON', 1002, '/duplicate.png', 'Y'),
                        (2003, NOW(), NOW(), 'Legacy Untargeted', 100, 'EMOTICON', NULL, NULL, 'Y'),
                        (2004, NOW(), NOW(), 'Orphan', 100, 'EMOTICON', 9999, NULL, 'Y')
                    """);
                isolated.update("""
                    INSERT INTO purchase_history
                        (purchase_id, created_at, modified_at, purchased_price, item_id, user_id)
                    VALUES (4001, NOW(), NOW(), 250, 2001, 3001)
                    """);
                isolated.update("""
                    INSERT INTO global_configs
                        (config_key, config_value, description, created_at, modified_at)
                    VALUES ('NOBICON_PRICE', 'invalid', 'legacy invalid price', NOW(), NOW())
                    """);

                postgresFlyway(schema, connection)
                    .load()
                    .migrate();

                assertEquals(100, isolated.queryForObject(
                    "SELECT price FROM shop_items WHERE item_type = 'EMOTICON' AND target_id = 1001",
                    Integer.class));
                assertEquals("Y", isolated.queryForObject(
                    "SELECT is_active FROM shop_items WHERE item_type = 'EMOTICON' AND target_id = 1001",
                    String.class));
                assertEquals(999, isolated.queryForObject(
                    "SELECT price FROM shop_items WHERE item_type = 'EMOTICON' AND target_id = 1002",
                    Integer.class));
                assertEquals("Existing Hidden", isolated.queryForObject(
                    "SELECT item_name FROM shop_items WHERE item_type = 'EMOTICON' AND target_id = 1002",
                    String.class));
                assertEquals("N", isolated.queryForObject(
                    "SELECT is_active FROM shop_items WHERE item_type = 'EMOTICON' AND target_id = 1002",
                    String.class));
                assertEquals(3, isolated.queryForObject(
                    "SELECT COUNT(*) FROM shop_items WHERE item_type = 'EMOTICON' AND target_id IS NULL",
                    Integer.class));
                assertEquals("N", isolated.queryForObject(
                    "SELECT is_active FROM shop_items WHERE item_id = 2003",
                    String.class));
                assertEquals("N", isolated.queryForObject(
                    "SELECT is_active FROM shop_items WHERE item_id = 2001",
                    String.class));
                assertEquals(0, isolated.queryForObject(
                    "SELECT COUNT(*) FROM shop_items WHERE item_id = 2001 AND target_id IS NOT NULL",
                    Integer.class));
                assertEquals("N", isolated.queryForObject(
                    "SELECT is_active FROM shop_items WHERE item_id = 2004",
                    String.class));
                assertEquals(0, isolated.queryForObject(
                    "SELECT COUNT(*) FROM shop_items WHERE item_id = 2004 AND target_id IS NOT NULL",
                    Integer.class));
                assertEquals(2001L, isolated.queryForObject(
                    "SELECT item_id FROM purchase_history WHERE purchase_id = 4001",
                    Long.class));
                assertEquals("100", isolated.queryForObject(
                    "SELECT config_value FROM global_configs WHERE config_key = 'NOBICON_PRICE'",
                    String.class));

                assertThrows(DuplicateKeyException.class, () -> isolated.update("""
                    INSERT INTO shop_items
                        (created_at, modified_at, item_name, price, item_type, target_id, is_active)
                    VALUES (NOW(), NOW(), 'Duplicate Target', 100, 'EMOTICON', 1001, 'N')
                    """));
            } finally {
                discardTemporaryTables(connection);
                connection.setSchema(originalSchema);
            }
        } finally {
            jdbcTemplate.execute("DROP SCHEMA IF EXISTS " + schema + " CASCADE");
        }
    }

    @Test
    void globalConfigContractMigrationSeedsMissingKeysAndPreservesOperatorValue() throws Exception {
        String schema = "global_config_migration_" + UUID.randomUUID().toString().replace("-", "");
        jdbcTemplate.execute("CREATE SCHEMA " + schema);

        try (Connection connection = dataSource.getConnection()) {
            String originalSchema = connection.getSchema();
            try {
                postgresFlyway(schema, connection)
                    .target(MigrationVersion.fromVersion("52"))
                    .load()
                    .migrate();

                connection.setSchema(schema);
                JdbcTemplate isolated = new JdbcTemplate(new SingleConnectionDataSource(connection, true));
                LocalDateTime operatorModifiedAt = LocalDateTime.of(2026, 1, 2, 3, 4, 5);
                isolated.update("""
                    INSERT INTO global_configs
                        (config_key, config_value, description, created_at, modified_at)
                    VALUES ('POINT_SIGNUP_BONUS', '777', 'operator override', ?, ?)
                    """, operatorModifiedAt, operatorModifiedAt);

                postgresFlyway(schema, connection)
                    .load()
                    .migrate();

                assertEquals("777", isolated.queryForObject(
                    "SELECT config_value FROM global_configs WHERE config_key = 'POINT_SIGNUP_BONUS'",
                    String.class));
                assertEquals("operator override", isolated.queryForObject(
                    "SELECT description FROM global_configs WHERE config_key = 'POINT_SIGNUP_BONUS'",
                    String.class));
                assertEquals(operatorModifiedAt, isolated.queryForObject(
                    "SELECT modified_at FROM global_configs WHERE config_key = 'POINT_SIGNUP_BONUS'",
                    LocalDateTime.class));
                assertEquals("500", isolated.queryForObject(
                    "SELECT config_value FROM global_configs WHERE config_key = 'POINT_BOARD_CREATE_COST'",
                    String.class));
                assertEquals("50", isolated.queryForObject(
                    "SELECT config_value FROM global_configs WHERE config_key = 'POINT_POST_CREATE_REWARD'",
                    String.class));
                assertEquals("10", isolated.queryForObject(
                    "SELECT config_value FROM global_configs WHERE config_key = 'POINT_COMMENT_CREATE_REWARD'",
                    String.class));
                assertEquals("신규 노비콘 상품 기본 가격 (기존 상품 가격에는 적용되지 않음)",
                    isolated.queryForObject(
                        "SELECT description FROM global_configs WHERE config_key = 'NOBICON_PRICE'",
                        String.class));
            } finally {
                discardTemporaryTables(connection);
                connection.setSchema(originalSchema);
            }
        } finally {
            jdbcTemplate.execute("DROP SCHEMA IF EXISTS " + schema + " CASCADE");
        }
    }

    @Test
    void advisoryTransactionLockAllowsOnlyOneConcurrentOwner() throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch firstHasLock = new CountDownLatch(1);
        CountDownLatch releaseFirst = new CountDownLatch(1);
        TransactionTemplate transactions = new TransactionTemplate(transactionManager);

        try {
            Future<Boolean> first = executor.submit(() -> transactions.execute(status -> {
                boolean acquired = aggregationLockRepository.tryAcquireTransactionLock();
                firstHasLock.countDown();
                await(releaseFirst);
                return acquired;
            }));

            assertTrue(firstHasLock.await(5, TimeUnit.SECONDS));
            Future<Boolean> second = executor.submit(() ->
                    transactions.execute(status -> aggregationLockRepository.tryAcquireTransactionLock()));

            assertFalse(second.get(5, TimeUnit.SECONDS));
            releaseFirst.countDown();
            assertTrue(first.get(5, TimeUnit.SECONDS));
        } finally {
            releaseFirst.countDown();
            executor.shutdownNow();
        }
    }

    @Test
    void oauthTicketStoresOnlyHashAndRollbackRestoresConsumption() {
        String email = "postgres-ticket-rollback@example.com";
        String ticket = ticketService.issue(email, null, "google", "provider-rollback");

        String storedHash = jdbcTemplate.queryForObject(
                "select ticket_hash from oauth_signup_tickets where email = ?",
                String.class,
                email);
        assertNotEquals(ticket, storedHash);
        assertEquals(tokenHashService.hashSha256(ticket), storedHash);

        TransactionTemplate transactions = new TransactionTemplate(transactionManager);
        transactions.executeWithoutResult(status -> {
            ticketService.consume(ticket);
            status.setRollbackOnly();
        });

        assertEquals(email, ticketService.consume(ticket).email());
    }

    @Test
    void oauthTicketCanBeConsumedOnlyOnceConcurrently() throws Exception {
        String ticket = ticketService.issue(
                "postgres-ticket-concurrent@example.com",
                "Concurrent",
                "google",
                "provider-concurrent");
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);

        try {
            List<Future<Boolean>> attempts = List.of(
                    executor.submit(() -> consumeAfter(start, ticket)),
                    executor.submit(() -> consumeAfter(start, ticket)));
            start.countDown();

            long successes = 0;
            for (Future<Boolean> attempt : attempts) {
                if (attempt.get(10, TimeUnit.SECONDS)) {
                    successes++;
                }
            }
            assertEquals(1, successes);
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void verificationSendLockSerializesTheSameEmailAndPurpose() throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch firstHasLock = new CountDownLatch(1);
        CountDownLatch releaseFirst = new CountDownLatch(1);
        CountDownLatch secondHasLock = new CountDownLatch(1);
        TransactionTemplate transactions = new TransactionTemplate(transactionManager);

        try {
            Future<?> first = executor.submit(() -> transactions.executeWithoutResult(status -> {
                verificationSendLockRepository.lock("same@example.com", VerificationPurpose.SIGNUP);
                firstHasLock.countDown();
                await(releaseFirst);
            }));

            assertTrue(firstHasLock.await(5, TimeUnit.SECONDS));
            Future<?> second = executor.submit(() -> transactions.executeWithoutResult(status -> {
                verificationSendLockRepository.lock("same@example.com", VerificationPurpose.SIGNUP);
                secondHasLock.countDown();
            }));

            assertFalse(secondHasLock.await(200, TimeUnit.MILLISECONDS));
            releaseFirst.countDown();
            first.get(5, TimeUnit.SECONDS);
            second.get(5, TimeUnit.SECONDS);
            assertTrue(secondHasLock.await(1, TimeUnit.SECONDS));
        } finally {
            releaseFirst.countDown();
            executor.shutdownNow();
        }
    }

    @Test
    void emailChangeCommitsRecoveryLinkRevocationAndTicketConsumptionTogether() {
        String suffix = uniqueSuffix();
        String password = "Example-pass42!";
        String previous = "previous-" + suffix + "@example.com";
        String next = "next-" + suffix + "@example.com";
        Long userId = userRepository.saveAndFlush(User.builder().loginId("email-" + suffix)
                .email(previous).password(passwordEncoder.encode(password)).displayName("Email " + suffix).build())
                .getUserId();
        String resetToken = createSentResetToken(userId);
        String code = "123456";
        LocalDateTime now = LocalDateTime.now(clock);
        jdbcTemplate.update("""
                INSERT INTO verification_codes
                    (created_at, modified_at, code, delivery_status, email, expiry_date,
                     is_ticket_consumed, is_verified, purpose, failed_attempts)
                VALUES (?, ?, ?, 'SENT', ?, ?, 'N', 'N', 'CHANGE_EMAIL', 0)
                """, now, now, tokenHashService.hashSha256(code), next, now.plusMinutes(10));
        String ticket = verificationCodeService.verifyCode(next, code, VerificationPurpose.CHANGE_EMAIL)
                .getVerificationTicket();

        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            userSecurityService.verifyAndChangeEmail(userId, next, ticket, password);
            status.setRollbackOnly();
        });
        assertEquals(previous, userRepository.findById(userId).orElseThrow().getEmail());
        assertEquals("N", jdbcTemplate.queryForObject(
                "SELECT is_used FROM password_reset_tokens WHERE user_id = ?", String.class, userId));

        userSecurityService.verifyAndChangeEmail(userId, next, ticket, password);
        assertEquals(next, userRepository.findById(userId).orElseThrow().getEmail());
        assertEquals("Y", jdbcTemplate.queryForObject(
                "SELECT is_ticket_consumed FROM verification_codes WHERE email = ?", String.class, next));
        BusinessException rejected = assertThrows(BusinessException.class,
                () -> passwordResetService.resetPasswordWithToken(resetToken, "New-password42!"));
        assertEquals(ErrorCode.USED_PASSWORD_RESET_TOKEN, rejected.getErrorCode());
    }

    private String createSentResetToken(Long userId) {
        String resetToken = UUID.randomUUID().toString();
        LocalDateTime now = LocalDateTime.now(clock);
        jdbcTemplate.update("""
                INSERT INTO password_reset_tokens (created_at, modified_at, delivery_status, expiry_date, is_used, token, user_id)
                VALUES (?, ?, 'SENT', ?, 'N', ?, ?)
                """, now, now, now.plusHours(1), tokenHashService.hashSha256(resetToken), userId);
        return resetToken;
    }

    @Test
    void passwordResetKeepsPushRestorableAfterTheOldBrowserAttemptsRefresh() {
        String unique = uniqueSuffix();
        User owner = userRepository.saveAndFlush(User.builder().loginId("reset-push-" + unique)
                .email("reset-push-" + unique + "@example.com").password("encoded").displayName("Reset Push").build());
        Long userId = owner.getUserId();
        TokenResponse oldTokens = issuePushCredentials(owner);
        UUID oldFamily = SessionAuthenticationToken.requireFamily(userId,
                jwtTokenProvider.authenticate(oldTokens.getAccessToken()));
        PushSubscriptionRequest request = pushSubscriptionRequest("https://push.example.test/reset-" + unique);
        Long subscriptionId = pushSubscriptionService.subscribe(userId, oldFamily, request).getSubscriptionId();
        String resetToken = createSentResetToken(userId);

        passwordResetService.resetPasswordWithToken(resetToken, "New-password42!");
        BusinessException rejection = assertThrows(BusinessException.class,
                () -> sessionTokenService.refresh(oldTokens.getRefreshToken()));
        assertEquals(ErrorCode.INVALID_REFRESH_TOKEN, rejection.getErrorCode());
        assertTrue(pushSubscriptions.findDispatchableById(userId, subscriptionId, LocalDateTime.now(clock)).isEmpty());
        UUID newFamily = issuePushSession(owner);
        assertTrue(pushSubscriptionService.restoreLegacySubscription(userId, newFamily, request));
        assertTrue(pushSubscriptionService.isSubscribed(userId, newFamily, request.getEndpoint()));
    }

    @Test
    void passwordResetUserVerificationTokenLockOrderSerializesConcurrentWorkers() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        User user = userRepository.saveAndFlush(User.builder()
                .loginId("password-lock-" + suffix)
                .email("password-lock-" + suffix + "@example.com")
                .password("password")
                .displayName("Password Lock")
                .build());
        LocalDateTime now = LocalDateTime.now();
        Long verificationId = jdbcTemplate.queryForObject("""
                INSERT INTO verification_codes (
                    created_at, modified_at, code, delivery_status, email, expiry_date,
                    is_ticket_consumed, is_verified, purpose
                ) VALUES (?, ?, ?, 'SENT', ?, ?, 'N', 'Y', 'PASSWORD_RESET')
                RETURNING verification_id
                """, Long.class, now, now, "hash", user.getEmail(), now.plusHours(1));
        Long tokenId = jdbcTemplate.queryForObject("""
                INSERT INTO password_reset_tokens (
                    created_at, modified_at, delivery_status, expiry_date, is_used,
                    token, user_id, verification_id
                ) VALUES (?, ?, 'SENT', ?, 'N', ?, ?, ?)
                RETURNING token_id
                """, Long.class, now, now, now.plusHours(1), tokenHashService.hashSha256(suffix),
                user.getUserId(), verificationId);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            List<Future<Boolean>> workers = List.of(
                    executor.submit(() -> lockPasswordResetState(start, user.getUserId(), verificationId, tokenId)),
                    executor.submit(() -> lockPasswordResetState(start, user.getUserId(), verificationId, tokenId)));
            start.countDown();
            assertTrue(workers.get(0).get(10, TimeUnit.SECONDS));
            assertTrue(workers.get(1).get(10, TimeUnit.SECONDS));
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void pointHistoryTargetIndexIsValidForBothAwardsAndReversals() {
        List<String> columns = jdbcTemplate.queryForList("""
                SELECT pg_get_indexdef(i.indexrelid, key.position, false)
                FROM pg_index i
                CROSS JOIN LATERAL generate_series(1, i.indnkeyatts) AS key(position)
                WHERE i.indrelid = 'point_histories'::regclass
                  AND i.indexrelid = 'idx_point_histories_user_target_type'::regclass
                  AND i.indisvalid AND i.indisready AND NOT i.indisunique AND i.indpred IS NULL
                ORDER BY key.position
                """, String.class);
        assertEquals(List.of("user_id", "related_type", "related_id", "type"), columns);
    }

    @Test
    void keywordPostDeliveryLookupCanUseItsValidPartialIndex() {
        String indexName = "idx_notification_delivery_jobs_keyword_post_receiver";
        Boolean valid = jdbcTemplate.queryForObject("""
                SELECT i.indisvalid
                FROM pg_index i
                JOIN pg_class c ON c.oid = i.indexrelid
                JOIN pg_namespace n ON n.oid = c.relnamespace
                WHERE n.nspname = current_schema() AND c.relname = ?
                """, Boolean.class, indexName);
        assertEquals(Boolean.TRUE, valid);

        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            status.setRollbackOnly();
            // The smoke database is small: force index eligibility, not a production cost estimate.
            // SET LOCAL is confined to this transaction and cannot affect other tests or pooled users.
            jdbcTemplate.execute("SET LOCAL enable_seqscan = off");
            List<String> plan = jdbcTemplate.queryForList("""
                    EXPLAIN (COSTS OFF)
                    SELECT job.* FROM notification_delivery_jobs job
                    WHERE job.notification_type = 'KEYWORD'
                      AND job.source_type = 'POST'
                      AND job.source_id = ?
                      AND job.receiver_user_id IN (?, ?)
                    ORDER BY job.created_at ASC, job.job_id ASC
                    """, String.class, 101L, 201L, 202L);
            String explanation = String.join("\n", plan);
            assertTrue(explanation.contains(indexName), explanation);
        });
    }

    @Test
    void notificationDeliveryInsertIsIdempotentUnderPostgresConcurrency() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        User receiver = userRepository.saveAndFlush(User.builder()
                .loginId("delivery-idempotent-" + suffix)
                .email("delivery-idempotent-" + suffix + "@example.com")
                .password("password")
                .displayName("Delivery Idempotent")
                .build());
        NotificationEvent event = new NotificationEvent(
                receiver, null, NotificationType.SYSTEM, NotificationSourceType.SYSTEM, 1L, "delivery");
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(8);
        try {
            List<Future<Integer>> inserts = java.util.stream.IntStream.range(0, 20)
                    .mapToObj(ignored -> executor.submit(() -> {
                        start.await(5, TimeUnit.SECONDS);
                        LocalDateTime now = LocalDateTime.now();
                        return notificationDeliveryJobRepository.insertIfAbsent(
                                NotificationDeliveryJob.from(event, now), now);
                    }))
                    .toList();
            start.countDown();
            int inserted = 0;
            for (Future<Integer> insert : inserts) {
                inserted += insert.get(10, TimeUnit.SECONDS);
            }
            assertEquals(1, inserted);
            assertTrue(notificationDeliveryJobRepository.findByEventId(event.getEventId()).isPresent());
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void notificationCleanupDeletesOnlyStillFailedRows() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        User receiver = userRepository.saveAndFlush(User.builder()
                .loginId("delivery-cleanup-" + suffix)
                .email("delivery-cleanup-" + suffix + "@example.com")
                .password("password")
                .displayName("Delivery Cleanup")
                .build());
        LocalDateTime failedAt = LocalDateTime.now().minusDays(60);
        LocalDateTime redrivenAt = LocalDateTime.now();

        NotificationDeliveryJob failed = terminalDeliveryJob(receiver, failedAt, "failed");
        NotificationDeliveryJob redriven = terminalDeliveryJob(receiver, failedAt, "redriven");
        assertTrue(redriven.redrive(redrivenAt));
        notificationDeliveryJobRepository.saveAllAndFlush(List.of(failed, redriven));

        int deleted = notificationDeliveryJobRepository.deleteFailedBatch(
                LocalDateTime.now().minusDays(30), 10);

        assertEquals(1, deleted);
        assertFalse(notificationDeliveryJobRepository.existsById(failed.getJobId()));
        assertTrue(notificationDeliveryJobRepository.existsById(redriven.getJobId()));
        assertEquals(NotificationDeliveryJob.Status.PENDING,
                notificationDeliveryJobRepository.findById(redriven.getJobId()).orElseThrow().getStatus());
    }

    @Test
    void orphanTagCleanupPreservesLinkedTagAndDeletesOnlyOrphan() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        User user = userRepository.saveAndFlush(User.builder()
                .loginId("tag-cleanup-" + suffix)
                .email("tag-cleanup-" + suffix + "@example.com")
                .password("password")
                .displayName("Tag Cleanup")
                .build());
        Board board = boardRepository.saveAndFlush(Board.builder()
                .boardName("Tag Cleanup " + suffix)
                .boardUrl("tag-cleanup-" + suffix)
                .creator(user)
                .build());
        Post post = postRepository.saveAndFlush(Post.builder()
                .title("Tag cleanup post")
                .contents("contents")
                .user(user)
                .board(board)
                .build());
        Tag orphan = tagRepository.saveAndFlush(new Tag("orphan-" + suffix));
        Tag linked = tagRepository.saveAndFlush(new Tag("linked-" + suffix));
        postTagRepository.saveAndFlush(PostTag.builder().post(post).tag(linked).build());
        LocalDateTime oldCreatedAt = LocalDateTime.now().minusDays(2);
        jdbcTemplate.update("UPDATE tags SET created_at = ? WHERE tag_id IN (?, ?)",
                oldCreatedAt, orphan.getTagId(), linked.getTagId());

        int deleted = tagRepository.deleteOrphanBatch(LocalDateTime.now().minusDays(1), 10);

        assertEquals(1, deleted);
        assertFalse(tagRepository.existsById(orphan.getTagId()));
        assertTrue(tagRepository.existsById(linked.getTagId()));
    }

    private NotificationDeliveryJob terminalDeliveryJob(User receiver, LocalDateTime failedAt, String content) {
        NotificationEvent event = new NotificationEvent(
                receiver, null, NotificationType.SYSTEM, NotificationSourceType.SYSTEM, 1L, content);
        NotificationDeliveryJob job = NotificationDeliveryJob.from(event, failedAt);
        job.claim(failedAt);
        assertTrue(job.fail("terminal", failedAt, failedAt, 1));
        return job;
    }

    private boolean lockPasswordResetState(
            CountDownLatch start, Long userId, Long verificationId, Long tokenId) throws InterruptedException {
        start.await(5, TimeUnit.SECONDS);
        return Boolean.TRUE.equals(new TransactionTemplate(transactionManager).execute(status -> {
            jdbcTemplate.queryForObject("SELECT user_id FROM users WHERE user_id = ? FOR UPDATE", Long.class, userId);
            jdbcTemplate.queryForObject("SELECT verification_id FROM verification_codes WHERE verification_id = ? FOR UPDATE",
                    Long.class, verificationId);
            jdbcTemplate.queryForObject("SELECT token_id FROM password_reset_tokens WHERE token_id = ? FOR UPDATE",
                    Long.class, tokenId);
            return true;
        }));
    }

    private boolean consumeAfter(CountDownLatch start, String ticket) throws InterruptedException {
        start.await(5, TimeUnit.SECONDS);
        try {
            ticketService.consume(ticket);
            return true;
        } catch (BusinessException expected) {
            return false;
        }
    }

    private FluentConfiguration postgresFlyway(String schema, Connection connection) throws SQLException {
        discardTemporaryTables(connection);
        configureMigrationSearchPath(schema, connection);
        return Flyway.configure()
                .configuration(Map.of(POSTGRES_TRANSACTIONAL_LOCK_PROPERTY, "false"))
                .dataSource(new SingleConnectionDataSource(connection, true))
                .schemas(schema)
                .defaultSchema(schema)
                .locations("classpath:db/migration");
    }

    private static void configureMigrationSearchPath(String schema, Connection connection) throws SQLException {
        // pg_trgm is installed once in public, while migration contract tests use isolated schemas.
        String quotedSchema = '"' + schema.replace("\"", "\"\"") + '"';
        try (var statement = connection.prepareStatement("SELECT set_config('search_path', ?, false)")) {
            statement.setString(1, quotedSchema + ", public");
            statement.execute();
        }
    }

    private static void discardTemporaryTables(Connection connection) throws SQLException {
        try (var statement = connection.createStatement()) {
            statement.execute("DISCARD TEMP");
        }
    }

    private static String uniqueSuffix() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    private static void await(CountDownLatch latch) {
        try {
            if (!latch.await(5, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Timed out while holding PostgreSQL advisory lock");
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while holding PostgreSQL advisory lock", exception);
        }
    }
}
