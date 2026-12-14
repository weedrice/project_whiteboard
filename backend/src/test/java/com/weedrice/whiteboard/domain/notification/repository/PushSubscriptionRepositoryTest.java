package com.weedrice.whiteboard.domain.notification.repository;

import com.weedrice.whiteboard.domain.auth.entity.RefreshToken;
import com.weedrice.whiteboard.domain.notification.entity.PushSubscription;
import com.weedrice.whiteboard.domain.notification.entity.PushDeliveryJob;
import com.weedrice.whiteboard.domain.notification.service.NotificationAccessInvalidationService;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import java.util.UUID;
import com.weedrice.whiteboard.domain.user.entity.User;
import com.weedrice.whiteboard.global.config.QuerydslConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

@DataJpaTest
@Import({QuerydslConfig.class, NotificationAccessInvalidationService.class})
class PushSubscriptionRepositoryTest {

    @Autowired
    private PushSubscriptionRepository repository;

    @Autowired
    private TestEntityManager entityManager;

    @Autowired
    private PushDeliveryJobRepository jobs;
    @Autowired
    private NotificationAccessInvalidationService invalidation;

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void revocationRedactsOnlyTargetFamiliesAndUnboundRowsStayUndeliverable(boolean revokeOthers) {
        User user = persistUser("push-sessions");
        UUID keep = UUID.randomUUID();
        UUID remove = UUID.randomUUID();
        LocalDateTime now = LocalDateTime.of(2026, 11, 30, 12, 0);
        persistFamily(user, keep, now.plusHours(1));
        persistFamily(user, remove, now.plusHours(1));
        PushSubscription retained = persistSubscription(user, "keep", keep);
        PushSubscription revoked = persistSubscription(user, "remove", remove);
        PushSubscription legacy = persistSubscription(user, "legacy");
        entityManager.flush();
        Long ownerId = user.getUserId();
        entityManager.clear();
        PushDeliveryJob keptJob = queue(retained.getSubscriptionId(), ownerId, now);
        PushDeliveryJob removedJob = queue(revoked.getSubscriptionId(), ownerId, now);
        entityManager.clear();

        if (revokeOthers) {
            invalidation.revokeOtherSessionFamiliesForLockedUser(ownerId, keep);
        } else {
            invalidation.revokeSessionFamilyForLockedUser(ownerId, remove);
        }
        entityManager.flush();
        entityManager.clear();

        assertThat(repository.findDispatchableByUserId(ownerId, now)).extracting(PushSubscription::getEndpoint)
                .containsExactly("keep");
        assertThat(repository.findDispatchableById(ownerId, legacy.getSubscriptionId(), now)).isEmpty();
        assertThat(repository.findDormantByEndpoint("legacy", now))
                .map(PushSubscription::getSubscriptionId).contains(legacy.getSubscriptionId());
        assertThat(repository.findDormantByEndpoint("keep", now)).isEmpty();
        assertThat(repository.findDormantByEndpoint("remove", now)).isEmpty();
        assertThat(repository.findById(revoked.getSubscriptionId())).isEmpty();
        assertThat(jobs.findById(removedJob.getJobId())).hasValueSatisfying(job -> {
            assertThat(job.getStatus()).isEqualTo(PushDeliveryJob.Status.EXPIRED);
            assertThat(job.getPayload()).isNull();
        });
        assertThat(jobs.findById(keptJob.getJobId())).hasValueSatisfying(job -> {
            assertThat(job.getStatus()).isEqualTo(PushDeliveryJob.Status.PENDING);
            assertThat(job.getPayload()).isEqualTo("message");
        });
    }

    @Test
    void enqueueSendAndRestoreUseTheSameAccountAndFamilyLifetime() {
        LocalDateTime now = LocalDateTime.of(2026, 11, 30, 12, 0);
        User owner = persistUser("push-lifetime");
        User other = persistUser("push-foreign");
        UUID family = UUID.randomUUID();
        PushSubscription subscription = persistSubscription(owner, "device", family);
        persistFamily(other, family, now.plusDays(1));
        persistFamily(owner, family, now.minusSeconds(1));
        persistFamily(owner, family, now.plusDays(1)).revoke();
        entityManager.flush();

        Long ownerId = owner.getUserId();
        Long id = subscription.getSubscriptionId();
        assertThat(repository.findDispatchableById(ownerId, id, now)).isEmpty();
        assertThat(repository.findDispatchableByUserId(ownerId, now)).isEmpty();
        assertThat(repository.isRegisteredForActiveFamily(ownerId, "device", family, now)).isFalse();
        assertThat(repository.hasRestorableRegistration(ownerId, "device", now)).isTrue();
        assertThat(repository.findDormantByEndpoint("device", now)).isPresent();
        assertThat(repository.hasRestorableRegistration(other.getUserId(), "device", now)).isFalse();

        persistFamily(owner, family, now.plusHours(2));
        entityManager.flush();
        assertThat(repository.findDispatchableById(ownerId, id, now)).isPresent();
        assertThat(repository.findDispatchableByUserId(ownerId, now)).hasSize(1);
        assertThat(repository.isRegisteredForActiveFamily(ownerId, "device", family, now)).isTrue();
        assertThat(repository.hasRestorableRegistration(ownerId, "device", now)).isFalse();
        assertThat(repository.findDormantByEndpoint("device", now)).isEmpty();
        assertThat(repository.findDispatchableById(ownerId, id, now.plusHours(3))).isEmpty();
    }

    private RefreshToken persistFamily(User user, UUID family, LocalDateTime expiresAt) {
        return entityManager.persist(RefreshToken.builder().user(user).sessionFamilyId(family)
                .ipAddress("127.0.0.1").tokenHash(UUID.randomUUID().toString()).expiresAt(expiresAt).build());
    }

    private PushDeliveryJob queue(Long subscriptionId, Long ownerId, LocalDateTime now) {
        PushSubscription current = repository.findById(subscriptionId).orElseThrow();
        return jobs.saveAndFlush(PushDeliveryJob.pending(UUID.randomUUID(), subscriptionId, ownerId,
                current.getEndpoint(), current.getP256dh(), current.getAuth(), current.getModifiedAt(), "message", now));
    }

    @Test
    void lockEndpointUsesTransactionScopedH2Fallback() {
        assertThatCode(() -> repository.lockEndpoint("https://push.example/endpoint"))
                .doesNotThrowAnyException();
    }

    @Test
    void userAgentChangeKeepsThePersistedDeliverySnapshot() {
        User user = persistUser("push-browser");
        PushSubscription subscription = persistSubscription(user, "device-browser");
        entityManager.flush();
        entityManager.clear();
        LocalDateTime previousVersion = repository.findById(subscription.getSubscriptionId())
                .orElseThrow().getModifiedAt();

        assertThat(repository.findOwnerIdByEndpoint("device-browser")).contains(user.getUserId());
        assertThat(repository.updateUserAgent(subscription.getSubscriptionId(), "new browser")).isOne();
        entityManager.clear();

        PushSubscription current = repository.findById(subscription.getSubscriptionId()).orElseThrow();
        assertThat(current.getUserAgent()).isEqualTo("new browser");
        assertThat(current.getModifiedAt()).isEqualTo(previousVersion);
    }

    @Test
    void conditionalCleanupPreservesSubscriptionUpdatedAfterSnapshot() {
        User user = User.builder()
                .loginId("push-cleanup-user")
                .email("push-cleanup@example.com")
                .password("password")
                .displayName("Push Cleanup User")
                .build();
        entityManager.persist(user);
        PushSubscription subscription = PushSubscription.builder()
                .user(user)
                .endpoint("https://push.example/reused")
                .p256dh("old-key")
                .auth("old-auth")
                .userAgent("browser")
                .build();
        entityManager.persistAndFlush(subscription);
        Long subscriptionId = subscription.getSubscriptionId();
        Long userId = user.getUserId();
        LocalDateTime staleModifiedAt = subscription.getModifiedAt();

        subscription.update(user, "new-key", "new-auth", "browser", java.util.UUID.randomUUID());
        repository.saveAndFlush(subscription);

        int staleDeleted = repository.deleteIfSnapshotMatches(
                subscriptionId,
                userId,
                "https://push.example/reused",
                "old-key",
                "old-auth",
                staleModifiedAt);
        entityManager.flush();
        entityManager.clear();

        assertThat(staleDeleted).isZero();
        PushSubscription current = repository.findById(subscriptionId).orElseThrow();
        int currentDeleted = repository.deleteIfSnapshotMatches(
                current.getSubscriptionId(),
                current.getUser().getUserId(),
                current.getEndpoint(),
                current.getP256dh(),
                current.getAuth(),
                current.getModifiedAt());
        entityManager.flush();
        entityManager.clear();

        assertThat(currentDeleted).isEqualTo(1);
        assertThat(repository.findById(subscriptionId)).isEmpty();
    }

    @Test
    void conditionalCleanupPreservesEndpointTransferredToAnotherUser() {
        User previousUser = persistUser("push-owner-a", "push-owner-a@example.com");
        User currentUser = persistUser("push-owner-b", "push-owner-b@example.com");
        PushSubscription subscription = PushSubscription.builder()
                .user(previousUser)
                .endpoint("https://push.example/transferred")
                .p256dh("same-key")
                .auth("same-auth")
                .userAgent("browser")
                .build();
        entityManager.persistAndFlush(subscription);
        Long subscriptionId = subscription.getSubscriptionId();
        Long previousUserId = previousUser.getUserId();
        LocalDateTime staleModifiedAt = subscription.getModifiedAt();

        subscription.update(currentUser, "same-key", "same-auth", "browser", java.util.UUID.randomUUID());
        repository.saveAndFlush(subscription);

        int deleted = repository.deleteIfSnapshotMatches(
                subscriptionId,
                previousUserId,
                "https://push.example/transferred",
                "same-key",
                "same-auth",
                staleModifiedAt);
        entityManager.flush();
        entityManager.clear();

        assertThat(deleted).isZero();
        assertThat(repository.findById(subscriptionId)).isPresent();
    }

    private User persistUser(String loginId, String email) {
        User user = User.builder()
                .loginId(loginId)
                .email(email)
                .password("password")
                .displayName(loginId)
                .build();
        entityManager.persist(user);
        return user;
    }
    @Test
    void membershipIsSpecificToUserAndEndpointAfterUnsubscribeAllAndReregister() {
        User user = persistUser("push-member");
        persistSubscription(user, "device-a");
        persistSubscription(user, "device-b");
        entityManager.flush();
        assertThat(repository.existsByUser_UserIdAndEndpoint(user.getUserId(), "device-b")).isTrue();

        repository.deleteAllByUserId(user.getUserId());
        entityManager.clear();
        User reloadedUser = entityManager.find(User.class, user.getUserId());
        persistSubscription(reloadedUser, "device-a");
        entityManager.flush();

        assertThat(repository.existsByUser_UserId(user.getUserId())).isTrue();
        assertThat(repository.existsByUser_UserIdAndEndpoint(user.getUserId(), "device-b")).isFalse();
        assertThat(repository.existsByUser_UserIdAndEndpoint(user.getUserId(), "device-a")).isTrue();
    }

    @Test
    void transferringAnEndpointRemovesMembershipOnlyFromItsPreviousOwner() {
        User previous = persistUser("push-previous");
        User current = persistUser("push-current");
        PushSubscription transferred = persistSubscription(previous, "shared-device");
        persistSubscription(previous, "other-device");
        transferred.update(current, "test-key", "test-auth", "test-browser", java.util.UUID.randomUUID());
        entityManager.flush();
        entityManager.clear();

        assertThat(repository.existsByUser_UserId(previous.getUserId())).isTrue();
        assertThat(repository.existsByUser_UserIdAndEndpoint(previous.getUserId(), "shared-device")).isFalse();
        assertThat(repository.existsByUser_UserIdAndEndpoint(current.getUserId(), "shared-device")).isTrue();
        assertThat(repository.existsByUser_UserIdAndEndpoint(current.getUserId(), "unknown-device")).isFalse();
    }

    private User persistUser(String loginId) {
        return entityManager.persist(User.builder().loginId(loginId).email(loginId + "@example.com")
                .password("test-password").displayName(loginId).build());
    }

    private PushSubscription persistSubscription(User user, String endpoint) {
        return persistSubscription(user, endpoint, null);
    }

    private PushSubscription persistSubscription(User user, String endpoint, UUID family) {
        return entityManager.persist(PushSubscription.builder().user(user).sessionFamilyId(family).endpoint(endpoint)
                .p256dh("test-key").auth("test-auth").userAgent("test-browser").build());
    }
}
