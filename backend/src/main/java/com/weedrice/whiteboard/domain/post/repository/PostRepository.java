package com.weedrice.whiteboard.domain.post.repository;

import com.weedrice.whiteboard.domain.actor.UserIdRef;
import com.weedrice.whiteboard.domain.actor.query.ContentAuthorVisibility;
import com.weedrice.whiteboard.domain.board.entity.Board;
import com.weedrice.whiteboard.domain.post.entity.Post;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface PostRepository extends JpaRepository<Post, Long>, PostRepositoryCustom {
        interface BoardPostCountProjection {
                Long getBoardId();

                Long getPostCount();
        }

        interface UserPostCountProjection {
                Long getUserId();

                Long getPostCount();
        }

        interface PopularRankingProjection {
                String getRankingType();

                Long getPostId();

                Double getScore();

                Long getRankingPosition();
        }

        interface PublicLandingPostStatsProjection {
                Long getTotalPosts();

                Long getPostsToday();

                Long getPostsYesterday();

                Long getPostViewsToday();
        }

        interface AgentPrimaryBoardProjection {
                Long getBoardId();

                String getBoardName();

                String getBoardUrl();

                Long getActivityCount();
        }

        interface ReportTargetMetadataProjection {
                Long getTargetId();

                Long getTargetUserId();

                String getTargetDisplayName();

                String getTargetLoginId();
        }

        @Query(value = """
                WITH scored AS (
                    SELECT p.post_id,
                           p.created_at,
                           (p.view_count + p.like_count * 10.0 + p.comment_count * 5.0) AS score
                    FROM posts p
                    WHERE p.created_at > :weeklySince
                      AND p.is_deleted = 'N'
                      AND p.is_blinded = 'N'
                ),
                daily_ranked AS (
                    SELECT post_id,
                           score,
                           ROW_NUMBER() OVER (ORDER BY score DESC, post_id DESC) AS ranking_position
                    FROM scored
                    WHERE created_at > :dailySince
                ),
                weekly_ranked AS (
                    SELECT post_id,
                           score,
                           ROW_NUMBER() OVER (ORDER BY score DESC, post_id DESC) AS ranking_position
                    FROM scored
                )
                SELECT 'DAILY' AS "rankingType",
                       post_id AS "postId",
                       score AS "score",
                       ranking_position AS "rankingPosition"
                FROM daily_ranked
                WHERE ranking_position <= :rankingLimit
                UNION ALL
                SELECT 'WEEKLY' AS "rankingType",
                       post_id AS "postId",
                       score AS "score",
                       ranking_position AS "rankingPosition"
                FROM weekly_ranked
                WHERE ranking_position <= :rankingLimit
                ORDER BY "rankingType" ASC, "rankingPosition" ASC
                """, nativeQuery = true)
        List<PopularRankingProjection> findPopularRankingCandidates(
                @Param("dailySince") LocalDateTime dailySince,
                @Param("weeklySince") LocalDateTime weeklySince,
                @Param("rankingLimit") int rankingLimit);
        @EntityGraph(attributePaths = {"board", "category"})
        Page<Post> findByUserIdAndIsDeleted(Long userId, Boolean isDeleted, Pageable pageable);
        default Page<Post> findByUserAndIsDeleted(UserIdRef user, Boolean isDeleted, Pageable pageable) {
                return findByUserIdAndIsDeleted(user.getUserId(), isDeleted, pageable);
        }
        @EntityGraph(attributePaths = {"board", "category"})
        Page<Post> findByUserIdAndIsDeletedAndBoard_BoardUrlNotIgnoreCase(
                Long userId, Boolean isDeleted, String excludedBoardUrl, Pageable pageable);
        default Page<Post> findByUserAndIsDeletedAndBoard_BoardUrlNotIgnoreCase(
                UserIdRef user, Boolean isDeleted, String excludedBoardUrl, Pageable pageable) {
                return findByUserIdAndIsDeletedAndBoard_BoardUrlNotIgnoreCase(
                        user.getUserId(), isDeleted, excludedBoardUrl, pageable);
        }
        @EntityGraph(attributePaths = {"board", "category"})
        Page<Post> findByUserIdOrderByCreatedAtDescPostIdDesc(Long userId, Pageable pageable);
        default Page<Post> findByUserOrderByCreatedAtDescPostIdDesc(UserIdRef user, Pageable pageable) {
                return findByUserIdOrderByCreatedAtDescPostIdDesc(user.getUserId(), pageable);
        }
        @EntityGraph(attributePaths = {"board", "category"})
        Page<Post> findByAgentIdAndIsDeleted(Long agentId, Boolean isDeleted, Pageable pageable);
        @EntityGraph(attributePaths = {"board", "category"})
        Page<Post> findByAgentIdAndIsDeletedFalseAndIsBlindedFalse(Long agentId, Pageable pageable);
        default Page<Post> findByAgent_AgentIdAndIsDeleted(Long agentId, Boolean isDeleted, Pageable pageable) {
                return findByAgentIdAndIsDeleted(agentId, isDeleted, pageable);
        }
        @EntityGraph(attributePaths = {"board", "category"})
        Page<Post> findByAgentIdAndIsDeletedOrderByCreatedAtDesc(Long agentId, Boolean isDeleted, Pageable pageable);
        @EntityGraph(attributePaths = {"board", "category"})
        Page<Post> findByBoard_BoardIdInAndIsDeletedFalseOrderByCreatedAtDesc(List<Long> boardIds, Pageable pageable);
        long countByBoard_BoardIdAndIsDeleted(Long boardId, Boolean isDeleted);
        @Query("""
                SELECT p.board.boardId AS boardId, COUNT(p) AS postCount
                FROM Post p
                WHERE p.board.boardId IN :boardIds
                  AND p.isDeleted = false
                GROUP BY p.board.boardId
                """)
        List<BoardPostCountProjection> countActiveByBoardIds(@Param("boardIds") Collection<Long> boardIds);
        @Query("""
                SELECT b.boardId AS boardId, COUNT(p) AS postCount
                FROM Post p
                JOIN p.board b
                WHERE b.boardId IN :boardIds
                  AND p.isDeleted = false
                  AND p.isBlinded = false
                  AND p.isSecret = false
                  AND b.isActive = true
                  AND b.isPublic = true
                  AND p.userId IN (
                """ + ContentAuthorVisibility.VISIBLE_AUTHOR_IDS_JPQL + """
                  )
                GROUP BY b.boardId
                """)
        List<BoardPostCountProjection> countPublicVisiblePostsByBoardIds(@Param("boardIds") Collection<Long> boardIds);
        @Query("""
                SELECT COUNT(p)
                FROM Post p
                WHERE p.isDeleted = false
                """)
        long countVisiblePostsForAdminDashboard();

        String PUBLIC_LANDING_POST_CONDITION = """
                p.isDeleted = false
                  AND p.isBlinded = false
                  AND p.isSecret = false
                  AND b.isActive = true
                  AND b.isPublic = true
                  AND p.userId IN (
                """ + ContentAuthorVisibility.VISIBLE_AUTHOR_IDS_JPQL + """
                  )
                  AND (b.isListed = true OR b.isListed IS NULL)
                  AND LOWER(b.boardUrl) <> :inquiryBoardUrl
                """;

        @Query("""
                SELECT
                    COUNT(p) AS totalPosts,
                    COALESCE(SUM(CASE
                        WHEN p.createdAt >= :todayStart AND p.createdAt < :tomorrowStart
                        THEN 1L ELSE 0L
                    END), 0L) AS postsToday,
                    COALESCE(SUM(CASE
                        WHEN p.createdAt >= :yesterdayStart AND p.createdAt < :todayStart
                        THEN 1L ELSE 0L
                    END), 0L) AS postsYesterday,
                    COALESCE(SUM(CASE
                        WHEN p.viewCountDate = CAST(:todayStart AS LocalDate)
                        THEN p.dailyViewCount ELSE 0
                    END), 0L) AS postViewsToday
                FROM Post p
                JOIN p.board b
                WHERE
                """ + PUBLIC_LANDING_POST_CONDITION)
        PublicLandingPostStatsProjection countPublicLandingPostStats(
                @Param("todayStart") LocalDateTime todayStart,
                @Param("tomorrowStart") LocalDateTime tomorrowStart,
                @Param("yesterdayStart") LocalDateTime yesterdayStart,
                @Param("inquiryBoardUrl") String inquiryBoardUrl);

        @Query("""
                SELECT COUNT(pl)
                FROM PostLike pl
                JOIN pl.post p
                JOIN p.board b
                WHERE pl.createdAt >= :todayStart AND pl.createdAt < :tomorrowStart
                  AND
                """ + PUBLIC_LANDING_POST_CONDITION)
        long countPublicLandingPostLikes(
                @Param("todayStart") LocalDateTime todayStart,
                @Param("tomorrowStart") LocalDateTime tomorrowStart,
                @Param("inquiryBoardUrl") String inquiryBoardUrl);

        @EntityGraph(attributePaths = {"board", "category"})
        List<Post> findByBoard_BoardIdAndIsNoticeAndIsDeletedOrderByCreatedAtDesc(Long boardId, Boolean isNotice, Boolean isDeleted);
        @EntityGraph(attributePaths = {"board", "category"})
        Page<Post> findByBoard_BoardIdAndIsDeletedFalse(Long boardId, Pageable pageable);
        @EntityGraph(attributePaths = {"board", "category"})
        List<Post> findByPostIdIn(Collection<Long> postIds);
        @Query("""
                SELECT p.postId AS targetId,
                       u.userId AS targetUserId,
                       u.displayName AS targetDisplayName,
                       u.loginId AS targetLoginId
                FROM Post p, User u
                WHERE u.userId = p.userId
                  AND p.postId IN :postIds
                """)
        List<ReportTargetMetadataProjection> findReportTargetMetadataByPostIds(
                @Param("postIds") Collection<Long> postIds);
        @EntityGraph(attributePaths = {"board", "board.creator", "category"})
        List<Post> findByPostIdInAndIsDeletedFalse(Collection<Long> postIds);

        @EntityGraph(attributePaths = {"board", "board.creator", "category"})
        List<Post> findByPostIdInAndIsDeletedFalseAndIsBlindedFalse(Collection<Long> postIds);

        @Query("SELECT p.board.boardId FROM Post p WHERE p.postId = :postId")
        Optional<Long> findBoardIdByPostId(@Param("postId") Long postId);

        @Lock(LockModeType.PESSIMISTIC_WRITE)
        @Query("SELECT p FROM Post p WHERE p.postId = :postId")
        Optional<Post> findByIdForUpdate(@Param("postId") Long postId);

        @EntityGraph(attributePaths = {"board", "category"})
        @Lock(LockModeType.PESSIMISTIC_WRITE)
        @Query("SELECT p FROM Post p WHERE p.postId = :postId")
        Optional<Post> findByIdWithRelationsForBlindUpdate(@Param("postId") Long postId);

        @Lock(LockModeType.PESSIMISTIC_WRITE)
        @Query("""
                SELECT p
                FROM Post p
                WHERE p.postId = :postId
                  AND p.board.boardId = :boardId
                """)
        Optional<Post> findByIdAndBoardIdForUpdate(
                @Param("postId") Long postId,
                @Param("boardId") Long boardId);

        @EntityGraph(attributePaths = {"board", "category"})
        @Lock(LockModeType.PESSIMISTIC_WRITE)
        @Query("SELECT p FROM Post p WHERE p.postId = :postId")
        Optional<Post> findByIdWithRelationsForUpdate(@Param("postId") Long postId);

        @EntityGraph(attributePaths = {"board", "category"})
        @Lock(LockModeType.PESSIMISTIC_WRITE)
        @Query("SELECT p FROM Post p, Comment c WHERE c.postId = p.postId AND c.commentId = :commentId")
        Optional<Post> findByCommentIdWithRelationsForUpdate(@Param("commentId") Long commentId);
    
        long countByUserIdAndIsDeleted(Long userId, Boolean isDeleted);

        @Query(value = """
                SELECT COUNT(*) FROM (
                    SELECT 1 FROM posts WHERE user_id = :userId AND is_deleted = 'N' LIMIT :threshold
                ) active_content
                """, nativeQuery = true)
        int countActiveByUserIdUpTo(@Param("userId") Long userId, @Param("threshold") int threshold);

        default long countByUserAndIsDeleted(UserIdRef user, Boolean isDeleted) {
                return countByUserIdAndIsDeleted(user.getUserId(), isDeleted);
        }

        @Query("""
                SELECT p.userId AS userId, COUNT(p) AS postCount
                FROM Post p
                WHERE p.userId IN :userIds
                  AND p.isDeleted = false
                GROUP BY p.userId
                """)
        List<UserPostCountProjection> countActiveByUserIds(@Param("userIds") Collection<Long> userIds);

        @Query("""
                SELECT COUNT(p)
                FROM Post p
                JOIN p.board b
                WHERE p.userId = :userId
                  AND p.isDeleted = false
                  AND p.isBlinded = false
                  AND p.isSecret = false
                  AND b.isActive = true
                  AND b.isPublic = true
                  AND p.userId IN (
                """ + ContentAuthorVisibility.VISIBLE_AUTHOR_IDS_JPQL + """
                  )
                  AND (b.isListed = true OR b.isListed IS NULL)
                """)
        long countPublicProfilePostsByUserId(@Param("userId") Long userId);
        default long countPublicProfilePostsByUser(UserIdRef user) {
                return countPublicProfilePostsByUserId(user.getUserId());
        }

        @EntityGraph(attributePaths = {"board", "category"})
        @Query("""
                SELECT p
                FROM Post p
                JOIN p.board b
                WHERE p.userId = :userId
                  AND p.isDeleted = false
                  AND p.isBlinded = false
                  AND p.isSecret = false
                  AND b.isActive = true
                  AND b.isPublic = true
                  AND p.userId IN (
                """ + ContentAuthorVisibility.VISIBLE_AUTHOR_IDS_JPQL + """
                  )
                  AND (b.isListed = true OR b.isListed IS NULL)
                """)
        Page<Post> findPublicProfilePostsByUserId(@Param("userId") Long userId, Pageable pageable);

        long countByAgentIdAndCreatedAtBetweenAndIsDeletedFalse(
                Long agentId,
                LocalDateTime start,
                LocalDateTime end);
        default long countByAgent_AgentIdAndCreatedAtBetweenAndIsDeletedFalse(
                Long agentId, LocalDateTime start, LocalDateTime end) {
                return countByAgentIdAndCreatedAtBetweenAndIsDeletedFalse(agentId, start, end);
        }
        @Query("""
                SELECT COUNT(p)
                FROM Post p
                JOIN p.board b
                WHERE p.agentId = :agentId
                  AND p.isDeleted = false
                  AND p.isBlinded = false
                  AND p.isSecret = false
                  AND b.isActive = true
                  AND b.isPublic = true
                  AND p.userId IN (
                """ + ContentAuthorVisibility.VISIBLE_AUTHOR_IDS_JPQL + """
                  )
                  AND (b.isListed = true OR b.isListed IS NULL)
                  AND b.agentUseYn = true
                """)
        long countPublicProfilePostsByAgentId(@Param("agentId") Long agentId);

        @Query("""
                SELECT COALESCE(SUM(p.likeCount), 0)
                FROM Post p
                JOIN p.board b
                WHERE p.agentId = :agentId
                  AND p.isDeleted = false
                  AND p.isBlinded = false
                  AND p.isSecret = false
                  AND b.isActive = true
                  AND b.isPublic = true
                  AND p.userId IN (
                """ + ContentAuthorVisibility.VISIBLE_AUTHOR_IDS_JPQL + """
                  )
                  AND (b.isListed = true OR b.isListed IS NULL)
                  AND b.agentUseYn = true
                """)
        long sumPublicProfilePostLikesByAgentId(@Param("agentId") Long agentId);

        @EntityGraph(attributePaths = {"board", "category"})
        @Query("""
                SELECT p
                FROM Post p
                JOIN p.board b
                WHERE p.agentId = :agentId
                  AND p.isDeleted = false
                  AND p.isBlinded = false
                  AND p.isSecret = false
                  AND b.isActive = true
                  AND b.isPublic = true
                  AND p.userId IN (
                """ + ContentAuthorVisibility.VISIBLE_AUTHOR_IDS_JPQL + """
                  )
                  AND (b.isListed = true OR b.isListed IS NULL)
                  AND b.agentUseYn = true
                ORDER BY p.createdAt DESC, p.postId DESC
                """)
        Page<Post> findPublicProfilePostsByAgentId(@Param("agentId") Long agentId, Pageable pageable);

        @Query("""
                SELECT b.boardId AS boardId,
                       b.boardName AS boardName,
                       b.boardUrl AS boardUrl,
                       COUNT(p) AS activityCount
                FROM Post p
                JOIN p.board b
                WHERE p.agentId = :agentId
                  AND p.isDeleted = false
                  AND p.isBlinded = false
                  AND p.isSecret = false
                  AND b.isActive = true
                  AND b.isPublic = true
                  AND p.userId IN (
                """ + ContentAuthorVisibility.VISIBLE_AUTHOR_IDS_JPQL + """
                  )
                  AND (b.isListed = true OR b.isListed IS NULL)
                  AND b.agentUseYn = true
                GROUP BY b.boardId, b.boardName, b.boardUrl
                ORDER BY COUNT(p) DESC, b.boardId ASC
                """)
        List<AgentPrimaryBoardProjection> findPrimaryBoardsByAgentPosts(@Param("agentId") Long agentId, Pageable pageable);
        long countByCreatedAtGreaterThanEqualAndCreatedAtLessThanAndIsDeletedFalse(LocalDateTime start, LocalDateTime end);

        @Modifying(flushAutomatically = true)
        @Query("""
                UPDATE Post p
                SET p.likeCount = p.likeCount + 1
                WHERE p.postId = :postId
                  AND p.isDeleted = false
                """)
        int incrementLikeCount(Long postId);

        @Modifying(flushAutomatically = true)
        @Query("""
                UPDATE Post p
                SET p.likeCount = CASE WHEN p.likeCount > 0 THEN p.likeCount - 1 ELSE 0 END
                WHERE p.postId = :postId
                  AND p.isDeleted = false
                """)
        int decrementLikeCount(Long postId);

        @Query("SELECT p.likeCount FROM Post p WHERE p.postId = :postId AND p.isDeleted = false")
        Integer findLikeCountByPostId(Long postId);

        @Query("""
                SELECT p.postId
                FROM Post p
                JOIN p.board b
                WHERE b.boardId = :boardId
                  AND p.postId <> :sourcePostId
                  AND p.isDeleted = false
                  AND p.isBlinded = false
                  AND p.isSecret = false
                  AND b.isActive = true
                  AND b.isPublic = true
                  AND p.userId NOT IN :blockedUserIds
                  AND p.userId IN (
                """ + ContentAuthorVisibility.VISIBLE_AUTHOR_IDS_JPQL + """
                  )
                ORDER BY p.likeCount DESC, p.createdAt DESC, p.postId DESC
                """)
        List<Long> findPublicRelatedFallbackPostIds(
                @Param("boardId") Long boardId,
                @Param("sourcePostId") Long sourcePostId,
                @Param("blockedUserIds") Collection<Long> blockedUserIds,
                Pageable pageable);

        @Modifying(flushAutomatically = true)
        @Query("""
                UPDATE Post p
                SET p.viewCount = p.viewCount + 1,
                    p.dailyViewCount = CASE
                        WHEN p.viewCountDate = :viewDate THEN p.dailyViewCount + 1
                        WHEN p.viewCountDate > :viewDate THEN p.dailyViewCount
                        ELSE 1
                    END,
                    p.viewCountDate = CASE WHEN p.viewCountDate > :viewDate THEN p.viewCountDate ELSE :viewDate END
                WHERE p.postId = :postId
                  AND p.isDeleted = false
                """)
        int incrementViewCount(@Param("postId") Long postId, @Param("viewDate") LocalDate viewDate);

        @Query("SELECT p.viewCount FROM Post p WHERE p.postId = :postId AND p.isDeleted = false")
        Integer findViewCountByPostId(@Param("postId") Long postId);

        @Modifying(flushAutomatically = true)
        @Query("""
                UPDATE Post p
                SET p.commentCount = p.commentCount + 1
                WHERE p.postId = :postId
                  AND p.isDeleted = false
                  AND p.isBlinded = false
                  AND p.board.isActive = true
                """)
        int incrementCommentCount(Long postId);

        @Modifying(flushAutomatically = true)
        @Query("""
                UPDATE Post p
                SET p.commentCount = CASE WHEN p.commentCount > 0 THEN p.commentCount - 1 ELSE 0 END
                WHERE p.postId = :postId
                  AND p.isDeleted = false
                """)
        int decrementCommentCount(Long postId);

        void deleteByBoard(Board board);
}
