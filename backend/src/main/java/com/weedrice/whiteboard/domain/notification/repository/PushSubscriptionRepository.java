package com.weedrice.whiteboard.domain.notification.repository;

import com.weedrice.whiteboard.domain.notification.entity.PushSubscription;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PushSubscriptionRepository
        extends JpaRepository<PushSubscription, Long>, PushSubscriptionRepositoryCustom {
    Optional<PushSubscription> findByEndpoint(String endpoint);

    @Query("SELECT ps.user.userId FROM PushSubscription ps WHERE ps.endpoint = :endpoint")
    Optional<Long> findOwnerIdByEndpoint(@Param("endpoint") String endpoint);

    // Browser metadata does not change the delivery snapshot's modifiedAt.
    @Modifying
    @Query("UPDATE PushSubscription ps SET ps.userAgent = :userAgent WHERE ps.subscriptionId = :id")
    int updateUserAgent(@Param("id") Long id, @Param("userAgent") String userAgent);

    List<PushSubscription> findByUser_UserId(Long userId);

    String ACTIVE_FAMILY = """
            (SELECT 1 FROM RefreshToken rt WHERE rt.user = ps.user
               AND rt.sessionFamilyId = ps.sessionFamilyId
               AND rt.isRevoked = false AND rt.expiresAt >= :now)
            """;

    String DISPATCHABLE = """
            FROM PushSubscription ps
            JOIN FETCH ps.user u
            WHERE u.userId = :userId AND u.status = 'ACTIVE' AND u.deletedAt IS NULL
              AND EXISTS
            """ + ACTIVE_FAMILY;

    @Query("SELECT ps " + DISPATCHABLE)
    List<PushSubscription> findDispatchableByUserId(@Param("userId") Long userId, @Param("now") LocalDateTime now);

    @Query("SELECT ps " + DISPATCHABLE + " AND ps.subscriptionId = :id")
    Optional<PushSubscription> findDispatchableById(@Param("userId") Long userId, @Param("id") Long id,
            @Param("now") LocalDateTime now);

    @Query("""
            SELECT CASE WHEN COUNT(ps) > 0 THEN true ELSE false END FROM PushSubscription ps
            WHERE ps.user.userId = :userId AND ps.endpoint = :endpoint AND ps.sessionFamilyId = :familyId
              AND EXISTS
            """ + ACTIVE_FAMILY)
    boolean isRegisteredForActiveFamily(@Param("userId") Long userId, @Param("endpoint") String endpoint,
            @Param("familyId") UUID familyId, @Param("now") LocalDateTime now);

    @Query("""
            SELECT CASE WHEN COUNT(ps) > 0 THEN true ELSE false END FROM PushSubscription ps
            WHERE ps.user.userId = :userId AND ps.endpoint = :endpoint AND NOT EXISTS
            """ + ACTIVE_FAMILY)
    boolean hasRestorableRegistration(@Param("userId") Long userId, @Param("endpoint") String endpoint,
            @Param("now") LocalDateTime now);

    @Query("""
            SELECT ps FROM PushSubscription ps WHERE ps.endpoint = :endpoint AND NOT EXISTS
            """ + ACTIVE_FAMILY)
    Optional<PushSubscription> findDormantByEndpoint(@Param("endpoint") String endpoint, @Param("now") LocalDateTime now);

    @Query("""
            SELECT ps.subscriptionId FROM PushSubscription ps
            WHERE ps.user.userId = :userId AND NOT EXISTS
            """ + ACTIVE_FAMILY + " ORDER BY ps.modifiedAt, ps.subscriptionId")
    List<Long> findOldestDormantIdsByUserId(@Param("userId") Long userId,
            @Param("now") LocalDateTime now, Pageable pageable);

    List<PushSubscription> findByUser_UserIdAndSessionFamilyId(Long userId, UUID sessionFamilyId);

    List<PushSubscription> findByUser_UserIdAndSessionFamilyIdNot(Long userId, UUID retainedFamilyId);

    boolean existsByUser_UserIdAndEndpoint(Long userId, String endpoint);

    boolean existsByUser_UserId(Long userId);

    long countByUser_UserId(Long userId);

    @Modifying
    @Query("DELETE FROM PushSubscription ps WHERE ps.user.userId = :userId")
    int deleteAllByUserId(@Param("userId") Long userId);

    @Modifying
    @Query(value = """
            DELETE FROM push_subscriptions
            WHERE subscription_id = :subscriptionId
              AND user_id = :userId
              AND endpoint = :endpoint
              AND p256dh = :p256dh
              AND auth = :auth
              AND modified_at = :modifiedAt
            """, nativeQuery = true)
    int deleteIfSnapshotMatches(
            @Param("subscriptionId") Long subscriptionId,
            @Param("userId") Long userId,
            @Param("endpoint") String endpoint,
            @Param("p256dh") String p256dh,
            @Param("auth") String auth,
            @Param("modifiedAt") LocalDateTime modifiedAt);
}
