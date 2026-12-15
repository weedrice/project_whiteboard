package com.weedrice.whiteboard.domain.notification.service;

import com.weedrice.whiteboard.domain.auth.repository.RefreshTokenRepository;
import com.weedrice.whiteboard.domain.notification.dto.PushSubscriptionRequest;
import com.weedrice.whiteboard.domain.notification.dto.PushSubscriptionResponse;
import com.weedrice.whiteboard.domain.notification.config.WebPushProperties;
import com.weedrice.whiteboard.domain.notification.entity.PushSubscription;
import com.weedrice.whiteboard.domain.notification.repository.PushDeliveryJobRepository;
import com.weedrice.whiteboard.domain.notification.repository.PushSubscriptionRepository;
import com.weedrice.whiteboard.domain.user.entity.User;
import com.weedrice.whiteboard.domain.user.service.UserSettingsService;
import com.weedrice.whiteboard.domain.user.service.UserWritableResolver;
import com.weedrice.whiteboard.global.exception.BusinessException;
import com.weedrice.whiteboard.global.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PushSubscriptionService {

    private final PushSubscriptionRepository pushSubscriptionRepository;
    private final PushDeliveryJobRepository pushDeliveryJobRepository;
    private final UserWritableResolver userWritableResolver;
    private final UserSettingsService userSettingsService;
    private final WebPushSubscriptionValidator subscriptionValidator;
    private final WebPushProperties webPushProperties;
    private final RefreshTokenRepository refreshTokenRepository;
    private final Clock clock;

    public boolean isSubscribed(Long userId, UUID familyId, String endpoint) {
        return pushSubscriptionRepository.isRegisteredForActiveFamily(userId, endpoint, familyId, LocalDateTime.now(clock));
    }

    public boolean isRecoverable(PushSubscriptionRequest request) {
        return pushSubscriptionRepository.findDormantByEndpoint(request.getEndpoint(), LocalDateTime.now(clock))
                .filter(subscription -> matchesRegistrationKeys(subscription, request.getKeys()))
                .isPresent();
    }

    private boolean matchesRegistrationKeys(PushSubscription subscription, PushSubscriptionRequest.Keys keys) {
        return WebPushSubscriptionValidator.matchesRegisteredKey(subscription.getP256dh(), keys.getP256dh())
                && WebPushSubscriptionValidator.matchesRegisteredKey(subscription.getAuth(), keys.getAuth());
    }

    @Transactional
    public boolean restoreLegacySubscription(Long userId, UUID familyId, PushSubscriptionRequest request) {
        String endpoint = request.getEndpoint();
        if (!pushSubscriptionRepository.hasRestorableRegistration(userId, endpoint, LocalDateTime.now(clock))) {
            return false;
        }

        // Recheck after the owner lock: another request may have restored or revoked this endpoint.
        pushSubscriptionRepository.lockEndpoint(endpoint);
        User owner = userWritableResolver.resolveForUpdate(userId);
        requireActiveSession(userId, familyId);
        PushSubscription previous = pushSubscriptionRepository.findByEndpoint(endpoint).orElse(null);
        if (previous == null || !userId.equals(previous.getUser().getUserId())
                || !matchesRegistrationKeys(previous, request.getKeys())) {
            return false;
        }
        if (previous.getSessionFamilyId() != null && isActiveSession(userId, previous.getSessionFamilyId())) {
            return false;
        }
        LocalDateTime previousModifiedAt = previous.getModifiedAt();
        previous.update(owner, previous.getP256dh(), previous.getAuth(), previous.getUserAgent(), familyId);
        pushSubscriptionRepository.saveAndFlush(previous);
        redactSupersededSnapshot(previous.getSubscriptionId(), previousModifiedAt);
        return true;
    }

    private boolean isActiveSession(Long userId, UUID familyId) {
        return refreshTokenRepository.existsBySessionFamilyIdAndUser_UserIdAndIsRevokedFalseAndExpiresAtGreaterThanEqual(
                familyId, userId, LocalDateTime.now(clock));
    }

    private void requireActiveSession(Long userId, UUID familyId) {
        if (!isActiveSession(userId, familyId)) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }
    }

    @Transactional
    public PushSubscriptionResponse subscribe(Long userId, UUID familyId, PushSubscriptionRequest request) {
        String endpoint = request.getEndpoint();
        try {
            subscriptionValidator.validateForRegistration(
                    endpoint,
                    request.getKeys().getP256dh(),
                    request.getKeys().getAuth());
        } catch (InvalidWebPushSubscriptionException exception) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR);
        }
        pushSubscriptionRepository.lockEndpoint(endpoint);

        Long ownerId = pushSubscriptionRepository.findOwnerIdByEndpoint(endpoint).orElse(null);
        List<User> lockedUsers = userWritableResolver.resolveForUpdateWithRelatedUsers(
                userId,
                ownerId == null || ownerId.equals(userId) ? List.of() : List.of(ownerId));
        User user = findLockedUser(lockedUsers, userId);
        requireActiveSession(userId, familyId);
        // Unsubscribe-all is serialized by the owner lock and can remove the row while we wait.
        PushSubscription existingSubscription = pushSubscriptionRepository.findByEndpoint(endpoint).orElse(null);
        Long previousUserId = existingSubscription == null ? null : existingSubscription.getUser().getUserId();
        Long previousSubscriptionId = existingSubscription == null ? null : existingSubscription.getSubscriptionId();
        java.time.LocalDateTime previousModifiedAt = existingSubscription == null
                ? null
                : existingSubscription.getModifiedAt();

        boolean createsSubscriptionForCurrentUser = existingSubscription == null
                || !userId.equals(previousUserId);
        if (!createsSubscriptionForCurrentUser
                && familyId.equals(existingSubscription.getSessionFamilyId())
                && matchesRegistrationKeys(existingSubscription, request.getKeys())) {
            if (!Objects.equals(existingSubscription.getUserAgent(), request.getUserAgent())) {
                pushSubscriptionRepository.updateUserAgent(previousSubscriptionId, request.getUserAgent());
            }
            userSettingsService.setPushEnabledForLockedUser(user, true);
            return PushSubscriptionResponse.from(existingSubscription);
        }
        if (createsSubscriptionForCurrentUser) {
            makeRoomForNewSubscription(userId);
        }

        PushSubscription subscription = existingSubscription == null
                ? PushSubscription.builder()
                        .user(user)
                        .endpoint(endpoint)
                        .p256dh(request.getKeys().getP256dh())
                        .auth(request.getKeys().getAuth())
                        .userAgent(request.getUserAgent())
                        .build()
                : existingSubscription;
        subscription.update(
                user,
                request.getKeys().getP256dh(),
                request.getKeys().getAuth(),
                request.getUserAgent(),
                familyId);
        PushSubscription saved = pushSubscriptionRepository.saveAndFlush(subscription);
        redactSupersededSnapshot(previousSubscriptionId, previousModifiedAt);
        userSettingsService.setPushEnabledForLockedUser(user, true);

        if (previousUserId != null && !previousUserId.equals(userId)) {
            User previousUser = findLockedUser(lockedUsers, previousUserId);
            userSettingsService.setPushEnabledForLockedUser(
                    previousUser,
                    pushSubscriptionRepository.existsByUser_UserId(previousUserId));
        }
        return PushSubscriptionResponse.from(saved);
    }

    @Transactional
    public void unsubscribe(Long userId, UUID familyId, PushSubscriptionRequest request) {
        pushSubscriptionRepository.lockEndpoint(request.getEndpoint());
        User user = userWritableResolver.resolveForUpdate(userId);
        PushSubscription current = pushSubscriptionRepository.findByEndpoint(request.getEndpoint())
                .filter(subscription -> userId.equals(subscription.getUser().getUserId())
                        && familyId.equals(subscription.getSessionFamilyId()))
                .orElse(null);
        if (current == null) {
            // A delayed request from another session must not change the current push preference.
            return;
        }
        pushSubscriptionRepository.delete(current);
        pushSubscriptionRepository.flush();
        pushDeliveryJobRepository.redactForSubscriptionSnapshot(
                current.getSubscriptionId(), current.getModifiedAt());
        userSettingsService.setPushEnabledForLockedUser(
                user,
                pushSubscriptionRepository.existsByUser_UserId(userId));
    }

    @Transactional
    public int unsubscribeAll(Long userId) {
        User user = userWritableResolver.resolveForUpdate(userId);
        pushDeliveryJobRepository.redactForReceiver(userId);
        int deleted = pushSubscriptionRepository.deleteAllByUserId(userId);
        pushSubscriptionRepository.flush();
        userSettingsService.setPushEnabledForLockedUser(user, false);
        return deleted;
    }

    private User findLockedUser(List<User> lockedUsers, Long userId) {
        return lockedUsers.stream()
                .filter(user -> userId.equals(user.getUserId()))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("Locked user not found"));
    }

    private int maxSubscriptionsPerUser() {
        int configuredLimit = webPushProperties.getMaxSubscriptionsPerUser();
        if (configuredLimit < 1) {
            throw new IllegalStateException("web-push.max-subscriptions-per-user must be positive");
        }
        return configuredLimit;
    }

    private void makeRoomForNewSubscription(Long userId) {
        long slotsNeeded = pushSubscriptionRepository.countByUser_UserId(userId) - maxSubscriptionsPerUser() + 1;
        if (slotsNeeded <= 0) {
            return;
        }
        // The owner lock serializes registrations, transfers, session rotation and restoration.
        List<Long> dormantIds = pushSubscriptionRepository.findOldestDormantIdsByUserId(
                userId, LocalDateTime.now(clock), PageRequest.ofSize(Math.toIntExact(slotsNeeded)));
        if (dormantIds.size() < slotsNeeded) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR);
        }
        pushDeliveryJobRepository.redactForRemovedSubscriptions(dormantIds);
        pushSubscriptionRepository.deleteAllByIdInBatch(dormantIds);
    }

    private void redactSupersededSnapshot(Long subscriptionId, java.time.LocalDateTime modifiedAt) {
        if (subscriptionId != null && modifiedAt != null) {
            pushDeliveryJobRepository.redactForSubscriptionSnapshot(subscriptionId, modifiedAt);
        }
    }
}
