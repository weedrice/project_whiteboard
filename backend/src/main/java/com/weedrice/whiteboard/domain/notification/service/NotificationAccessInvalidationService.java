package com.weedrice.whiteboard.domain.notification.service;

import com.weedrice.whiteboard.domain.notification.entity.PushSubscription;
import com.weedrice.whiteboard.domain.user.repository.UserSettingsRepository;
import com.weedrice.whiteboard.domain.notification.repository.PushDeliveryJobRepository;
import com.weedrice.whiteboard.domain.notification.repository.PushSubscriptionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class NotificationAccessInvalidationService {

    private final PushSubscriptionRepository pushSubscriptionRepository;
    private final PushDeliveryJobRepository pushDeliveryJobRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final UserSettingsRepository userSettingsRepository;

    @Transactional(propagation = Propagation.MANDATORY)
    public void revokeForLockedUser(Long userId) {
        pushDeliveryJobRepository.redactForReceiver(userId);
        pushSubscriptionRepository.deleteAllByUserId(userId);
        disconnectUserAfterCommit(userId);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void disconnectUserAfterCommit(Long userId) {
        if (userId != null) {
            eventPublisher.publishEvent(NotificationStreamInvalidationEvent.disconnectUser(userId));
        }
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void revokeSessionFamilyForLockedUser(Long userId, UUID sessionFamilyId) {
        if (userId != null && sessionFamilyId != null) {
            revokeSubscriptions(userId,
                    pushSubscriptionRepository.findByUser_UserIdAndSessionFamilyId(userId, sessionFamilyId));
            eventPublisher.publishEvent(
                    NotificationStreamInvalidationEvent.disconnectSessionFamily(userId, sessionFamilyId));
        }
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void revokeOtherSessionFamiliesForLockedUser(Long userId, UUID retainedSessionFamilyId) {
        if (userId != null && retainedSessionFamilyId != null) {
            revokeSubscriptions(userId, pushSubscriptionRepository.findByUser_UserIdAndSessionFamilyIdNot(
                    userId, retainedSessionFamilyId));
            eventPublisher.publishEvent(NotificationStreamInvalidationEvent.disconnectOtherSessionFamilies(
                    userId,
                    retainedSessionFamilyId));
        }
    }

    private void revokeSubscriptions(Long userId, List<PushSubscription> subscriptions) {
        if (subscriptions.isEmpty()) {
            return;
        }
        for (PushSubscription subscription : subscriptions) {
            pushDeliveryJobRepository.redactForSubscriptionSnapshot(
                    subscription.getSubscriptionId(), subscription.getModifiedAt());
        }
        pushSubscriptionRepository.deleteAllInBatch(subscriptions);
        if (!pushSubscriptionRepository.existsByUser_UserId(userId)) {
            userSettingsRepository.findById(userId).ifPresent(settings -> settings.setPushEnabled(false));
        }
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void invalidateCommentTopicAfterCommit(Long postId) {
        eventPublisher.publishEvent(NotificationStreamInvalidationEvent.invalidatePost(postId));
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void invalidateCommentTopicsForBoardAfterCommit(Long boardId) {
        eventPublisher.publishEvent(NotificationStreamInvalidationEvent.invalidateBoard(boardId));
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void invalidateCommentTopicsForUsersAfterCommit(Long... userIds) {
        if (userIds == null) {
            return;
        }
        for (Long userId : userIds) {
            if (userId != null) {
                eventPublisher.publishEvent(NotificationStreamInvalidationEvent.invalidateUserTopics(userId));
            }
        }
    }
}
