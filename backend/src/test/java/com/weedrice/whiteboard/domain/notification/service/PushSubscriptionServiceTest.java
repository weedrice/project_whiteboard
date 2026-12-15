package com.weedrice.whiteboard.domain.notification.service;

import com.weedrice.whiteboard.domain.auth.repository.RefreshTokenRepository;
import com.weedrice.whiteboard.domain.notification.dto.PushSubscriptionRequest;
import com.weedrice.whiteboard.domain.notification.config.WebPushProperties;
import com.weedrice.whiteboard.domain.notification.entity.PushSubscription;
import com.weedrice.whiteboard.domain.notification.repository.PushDeliveryJobRepository;
import com.weedrice.whiteboard.domain.notification.repository.PushSubscriptionRepository;
import com.weedrice.whiteboard.domain.user.entity.User;
import com.weedrice.whiteboard.domain.user.service.UserSettingsService;
import com.weedrice.whiteboard.domain.user.service.UserWritableResolver;
import com.weedrice.whiteboard.global.exception.BusinessException;
import com.weedrice.whiteboard.global.exception.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.Optional;
import java.util.Base64;
import java.util.HexFormat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PushSubscriptionServiceTest {

    @Test
    void requestToStringDoesNotExposePushCredentials() {
        PushSubscriptionRequest request = request("https://push.example/secret-endpoint");

        assertThat(request.toString())
                .doesNotContain("secret-endpoint", request.getKeys().getP256dh(), request.getKeys().getAuth())
                .contains("endpointPresent=true", "keysPresent=true");
    }

    private static final UUID FAMILY = UUID.randomUUID();
    @Mock RefreshTokenRepository refreshTokens;
    @Mock PushSubscriptionRepository repository;
    @Mock PushDeliveryJobRepository jobs;
    @Mock UserWritableResolver userResolver;
    @Mock UserSettingsService settingsService;
    @Mock WebPushHostResolver hostResolver;
    PushSubscriptionService service;
    WebPushProperties properties;

    @BeforeEach
    void setUp() {
        properties = new WebPushProperties();
        properties.setAllowedHosts(List.of("push.example"));
        service = new PushSubscriptionService(
                repository,
                jobs,
                userResolver,
                settingsService,
                new WebPushSubscriptionValidator(properties, hostResolver),
                properties, refreshTokens, Clock.systemUTC());
        lenient().when(refreshTokens.existsBySessionFamilyIdAndUser_UserIdAndIsRevokedFalseAndExpiresAtGreaterThanEqual(
                eq(FAMILY), anyLong(), any())).thenReturn(true);
    }

    @Test
    void subscriptionStatusUsesTheCurrentUserAndExactEndpoint() {
        when(repository.isRegisteredForActiveFamily(eq(7L), eq("https://push.example/device-a"), eq(FAMILY), any())).thenReturn(true);

        assertThat(service.isSubscribed(7L, FAMILY, "https://push.example/device-a")).isTrue();
        assertThat(service.isSubscribed(7L, FAMILY, "https://push.example/device-b")).isFalse();
        assertThat(service.isSubscribed(8L, FAMILY, "https://push.example/device-a")).isFalse();
        verify(repository, never()).findByEndpoint(org.mockito.ArgumentMatchers.anyString());
        verify(settingsService, never()).setPushEnabled(org.mockito.ArgumentMatchers.anyLong(), org.mockito.ArgumentMatchers.anyBoolean());
    }

    @Test
    void recoveryProbeRequiresBothBrowserKeysAndNeverChangesTheSubscription() {
        PushSubscriptionRequest proof = request("https://push.example/paused");
        PushSubscriptionRequest.Keys keys = proof.getKeys();
        PushSubscription stored = PushSubscription.builder().endpoint(proof.getEndpoint())
                .p256dh(keys.getP256dh()).auth(keys.getAuth()).build();
        when(repository.findDormantByEndpoint(eq(proof.getEndpoint()), any())).thenReturn(Optional.of(stored));

        assertThat(service.isRecoverable(proof)).isTrue();
        keys.setP256dh("different-key");
        assertThat(service.isRecoverable(proof)).isFalse();
        keys.setP256dh(stored.getP256dh());
        keys.setAuth("different-secret");
        assertThat(service.isRecoverable(proof)).isFalse();
        assertThat(service.isRecoverable(request("https://push.example/missing"))).isFalse();
        verify(repository, never()).lockEndpoint(any());
        verify(repository, never()).saveAndFlush(any());
        verifyNoInteractions(refreshTokens, userResolver, hostResolver, jobs, settingsService);
    }

    @Test
    void subscribeCreatesNewEndpointAndEnablesPush() {
        User user = mock(User.class);
        PushSubscriptionRequest request = request("https://push.example/new");
        when(user.getUserId()).thenReturn(7L);
        when(repository.findByEndpoint(request.getEndpoint())).thenReturn(Optional.empty());
        when(userResolver.resolveForUpdateWithRelatedUsers(7L, List.of())).thenReturn(List.of(user));
        when(repository.saveAndFlush(org.mockito.ArgumentMatchers.any())).thenAnswer(invocation -> invocation.getArgument(0));

        assertEquals(request.getEndpoint(), service.subscribe(7L, FAMILY, request).getEndpoint());

        verify(repository).lockEndpoint(request.getEndpoint());
        verify(repository).saveAndFlush(org.mockito.ArgumentMatchers.argThat(subscription ->
                request.getEndpoint().equals(subscription.getEndpoint()) && subscription.getUser() == user));
        verify(settingsService).setPushEnabledForLockedUser(user, true);
    }

    @Test
    void subscribeMovesExistingEndpointAndDisablesPreviousUserWithoutAnotherSubscription() {
        User currentUser = mock(User.class);
        User previousUser = mock(User.class);
        PushSubscription existing = mock(PushSubscription.class);
        PushSubscriptionRequest request = request("https://push.example/existing");
        when(currentUser.getUserId()).thenReturn(8L);
        when(previousUser.getUserId()).thenReturn(7L);
        when(existing.getUser()).thenReturn(previousUser);
        LocalDateTime snapshotTime = LocalDateTime.of(2026, 11, 20, 10, 0);
        when(existing.getSubscriptionId()).thenReturn(13L);
        when(existing.getModifiedAt()).thenReturn(snapshotTime);
        when(repository.findOwnerIdByEndpoint(request.getEndpoint())).thenReturn(Optional.of(7L));
        when(repository.findByEndpoint(request.getEndpoint())).thenReturn(Optional.of(existing));
        when(userResolver.resolveForUpdateWithRelatedUsers(8L, List.of(7L)))
                .thenReturn(List.of(previousUser, currentUser));
        when(repository.saveAndFlush(existing)).thenReturn(existing);
        when(existing.getEndpoint()).thenReturn(request.getEndpoint());
        when(repository.existsByUser_UserId(7L)).thenReturn(false);

        service.subscribe(8L, FAMILY, request);

        verify(repository).lockEndpoint(request.getEndpoint());
        verify(existing).update(
                currentUser,
                request.getKeys().getP256dh(),
                request.getKeys().getAuth(),
                "browser", FAMILY);
        verify(settingsService).setPushEnabledForLockedUser(currentUser, true);
        verify(settingsService).setPushEnabledForLockedUser(previousUser, false);
        verify(jobs).redactForSubscriptionSnapshot(13L, snapshotTime);
    }

    @Test
    void subscribeKeepsPreviousUserEnabledWhenAnotherSubscriptionRemains() {
        User currentUser = mock(User.class);
        User previousUser = mock(User.class);
        PushSubscription existing = mock(PushSubscription.class);
        PushSubscriptionRequest request = request("https://push.example/transferred");
        when(currentUser.getUserId()).thenReturn(12L);
        when(previousUser.getUserId()).thenReturn(11L);
        when(repository.findOwnerIdByEndpoint(request.getEndpoint())).thenReturn(Optional.of(11L));
        when(existing.getUser()).thenReturn(previousUser);
        when(existing.getEndpoint()).thenReturn(request.getEndpoint());
        when(repository.findByEndpoint(request.getEndpoint())).thenReturn(Optional.of(existing));
        when(userResolver.resolveForUpdateWithRelatedUsers(12L, List.of(11L)))
                .thenReturn(List.of(previousUser, currentUser));
        when(repository.saveAndFlush(existing)).thenReturn(existing);
        when(repository.existsByUser_UserId(11L)).thenReturn(true);

        service.subscribe(12L, FAMILY, request);

        verify(settingsService).setPushEnabledForLockedUser(previousUser, true);
    }

    @Test
    void subscribeRejectsDisallowedEndpointBeforeTakingLocks() {
        PushSubscriptionRequest request = request("https://attacker.example/push");

        assertThatThrownBy(() -> service.subscribe(7L, FAMILY, request))
                .isInstanceOfSatisfying(BusinessException.class,
                        exception -> assertEquals(ErrorCode.VALIDATION_ERROR, exception.getErrorCode()));

        verify(repository, never()).lockEndpoint(request.getEndpoint());
        verify(userResolver, never()).resolveForUpdateWithRelatedUsers(
                org.mockito.ArgumentMatchers.anyLong(), org.mockito.ArgumentMatchers.anyList());
    }

    @Test
    void subscribeRejectsNewEndpointAtUserSubscriptionLimit() {
        properties.setMaxSubscriptionsPerUser(2);
        User user = mock(User.class);
        PushSubscriptionRequest request = request("https://push.example/third");
        when(user.getUserId()).thenReturn(7L);
        when(repository.findByEndpoint(request.getEndpoint())).thenReturn(Optional.empty());
        when(userResolver.resolveForUpdateWithRelatedUsers(7L, List.of())).thenReturn(List.of(user));
        when(repository.countByUser_UserId(7L)).thenReturn(2L);

        assertThatThrownBy(() -> service.subscribe(7L, FAMILY, request))
                .isInstanceOf(BusinessException.class);

        verify(repository, never()).saveAndFlush(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void loweredLimitRejectsRegistrationWithoutRemovingAnyDormantSubscriptionWhenActiveDevicesFillTheLimit() {
        properties.setMaxSubscriptionsPerUser(2);
        User user = mock(User.class);
        when(user.getUserId()).thenReturn(7L);
        when(userResolver.resolveForUpdateWithRelatedUsers(7L, List.of())).thenReturn(List.of(user));
        when(repository.countByUser_UserId(7L)).thenReturn(3L);
        when(repository.findOldestDormantIdsByUserId(eq(7L), any(), eq(PageRequest.ofSize(2))))
                .thenReturn(List.of(13L));

        assertThatThrownBy(() -> service.subscribe(7L, FAMILY, request("https://push.example/new")))
                .isInstanceOfSatisfying(BusinessException.class,
                        exception -> assertEquals(ErrorCode.VALIDATION_ERROR, exception.getErrorCode()));

        verifyNoInteractions(jobs, settingsService);
        verify(repository, never()).deleteAllByIdInBatch(anyList());
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void subscribeUpdatesOwnedEndpointEvenAtUserSubscriptionLimit() {
        properties.setMaxSubscriptionsPerUser(1);
        User user = mock(User.class);
        PushSubscription existing = mock(PushSubscription.class);
        PushSubscriptionRequest request = request("https://push.example/existing-owned");
        when(user.getUserId()).thenReturn(7L);
        when(existing.getUser()).thenReturn(user);
        when(existing.getEndpoint()).thenReturn(request.getEndpoint());
        LocalDateTime snapshotTime = LocalDateTime.of(2026, 11, 20, 10, 0);
        when(existing.getSubscriptionId()).thenReturn(13L);
        when(existing.getModifiedAt()).thenReturn(snapshotTime);
        when(existing.getSessionFamilyId()).thenReturn(FAMILY);
        when(existing.getP256dh()).thenReturn(request.getKeys().getP256dh());
        when(existing.getAuth()).thenReturn("previous-auth");
        when(repository.findByEndpoint(request.getEndpoint())).thenReturn(Optional.of(existing));
        when(userResolver.resolveForUpdateWithRelatedUsers(7L, List.of())).thenReturn(List.of(user));
        when(repository.saveAndFlush(existing)).thenReturn(existing);

        service.subscribe(7L, FAMILY, request);

        verify(repository, never()).countByUser_UserId(7L);
        verify(existing).update(user, request.getKeys().getP256dh(), request.getKeys().getAuth(), "browser", FAMILY);
        verify(jobs).redactForSubscriptionSnapshot(13L, snapshotTime);
    }

    @ParameterizedTest
    @ValueSource(strings = {"browser", "earlier browser"})
    void registeringSameDeliveryKeysPreservesQueuedJobs(String previousUserAgent) {
        User user = mock(User.class);
        when(user.getUserId()).thenReturn(7L);
        PushSubscriptionRequest request = request("https://push.example/same");
        PushSubscription subscription = PushSubscription.builder().user(user).sessionFamilyId(FAMILY).endpoint(request.getEndpoint())
                .p256dh(request.getKeys().getP256dh()).auth(request.getKeys().getAuth())
                .userAgent(previousUserAgent).build();
        ReflectionTestUtils.setField(subscription, "subscriptionId", 13L);
        ReflectionTestUtils.setField(subscription, "modifiedAt", LocalDateTime.of(2026, 11, 20, 10, 0));
        when(repository.findOwnerIdByEndpoint(request.getEndpoint())).thenReturn(Optional.of(7L));
        when(userResolver.resolveForUpdateWithRelatedUsers(7L, List.of())).thenReturn(List.of(user));
        when(repository.findByEndpoint(request.getEndpoint())).thenReturn(Optional.of(subscription));

        assertThat(service.subscribe(7L, FAMILY, request).getSubscriptionId()).isEqualTo(13L);

        var registration = org.mockito.Mockito.inOrder(repository, userResolver);
        registration.verify(repository).lockEndpoint(request.getEndpoint());
        registration.verify(repository).findOwnerIdByEndpoint(request.getEndpoint());
        registration.verify(userResolver).resolveForUpdateWithRelatedUsers(7L, List.of());
        registration.verify(repository).findByEndpoint(request.getEndpoint());
        verify(repository, never()).saveAndFlush(org.mockito.ArgumentMatchers.any());
        verify(repository, org.mockito.Mockito.times(previousUserAgent.equals("browser") ? 0 : 1))
                .updateUserAgent(13L, "browser");
        verify(settingsService).setPushEnabledForLockedUser(user, true);
        verifyNoInteractions(jobs);
    }

    @Test
    void registeringEquivalentBase64UrlKeysPreservesTheOriginalSnapshotEncoding() {
        User user = mock(User.class);
        when(user.getUserId()).thenReturn(7L);
        PushSubscriptionRequest request = request("https://push.example/padded");
        String storedPublicKey = request.getKeys().getP256dh() + "=";
        String storedAuth = request.getKeys().getAuth();
        request.getKeys().setAuth(storedAuth + "==");
        PushSubscription subscription = PushSubscription.builder().user(user).sessionFamilyId(FAMILY).endpoint(request.getEndpoint())
                .p256dh(storedPublicKey).auth(storedAuth).userAgent("browser").build();
        ReflectionTestUtils.setField(subscription, "subscriptionId", 13L);
        ReflectionTestUtils.setField(subscription, "modifiedAt", LocalDateTime.of(2026, 11, 20, 10, 0));
        when(repository.findOwnerIdByEndpoint(request.getEndpoint())).thenReturn(Optional.of(7L));
        when(userResolver.resolveForUpdateWithRelatedUsers(7L, List.of())).thenReturn(List.of(user));
        when(repository.findByEndpoint(request.getEndpoint())).thenReturn(Optional.of(subscription));

        assertThat(service.subscribe(7L, FAMILY, request).getSubscriptionId()).isEqualTo(13L);

        assertThat(subscription.getP256dh()).isEqualTo(storedPublicKey);
        assertThat(subscription.getAuth()).isEqualTo(storedAuth);
        verify(repository, never()).saveAndFlush(org.mockito.ArgumentMatchers.any());
        verifyNoInteractions(jobs);
    }

    @Test
    void registrationRequiresFamilyToStillBeActiveAfterOwnerLock() {
        User user = mock(User.class);
        when(user.getUserId()).thenReturn(7L);
        when(userResolver.resolveForUpdateWithRelatedUsers(7L, List.of())).thenReturn(List.of(user));
        when(refreshTokens.existsBySessionFamilyIdAndUser_UserIdAndIsRevokedFalseAndExpiresAtGreaterThanEqual(
                eq(FAMILY), eq(7L), any())).thenReturn(false);

        assertThatThrownBy(() -> service.subscribe(7L, FAMILY, request("https://push.example/new")))
                .isInstanceOfSatisfying(BusinessException.class,
                        failure -> assertEquals(ErrorCode.UNAUTHORIZED, failure.getErrorCode()));
        var order = org.mockito.Mockito.inOrder(userResolver, refreshTokens);
        order.verify(userResolver).resolveForUpdateWithRelatedUsers(7L, List.of());
        order.verify(refreshTokens).existsBySessionFamilyIdAndUser_UserIdAndIsRevokedFalseAndExpiresAtGreaterThanEqual(
                eq(FAMILY), eq(7L), any());
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void legacyRestoreRequiresBothKeysAndDiscardsPendingUnboundSnapshots() {
        User owner = mock(User.class);
        when(owner.getUserId()).thenReturn(7L);
        PushSubscriptionRequest request = request("https://push.example/legacy");
        PushSubscription legacy = PushSubscription.builder().user(owner).endpoint(request.getEndpoint())
                .auth(request.getKeys().getAuth()).p256dh(request.getKeys().getP256dh()).build();
        LocalDateTime previousVersion = LocalDateTime.of(2026, 11, 15, 12, 0);
        ReflectionTestUtils.setField(legacy, "subscriptionId", 9L);
        ReflectionTestUtils.setField(legacy, "modifiedAt", previousVersion);
        when(repository.hasRestorableRegistration(eq(7L), eq(request.getEndpoint()), any()))
                .thenReturn(true);
        when(userResolver.resolveForUpdate(7L)).thenReturn(owner);
        when(repository.findByEndpoint(request.getEndpoint())).thenReturn(Optional.of(legacy));

        request.getKeys().setAuth("different");
        assertThat(service.restoreLegacySubscription(7L, FAMILY, request)).isFalse();
        assertThat(legacy.getSessionFamilyId()).isNull();
        verify(repository, never()).saveAndFlush(any());
        request.getKeys().setAuth(legacy.getAuth());
        assertThat(service.restoreLegacySubscription(7L, FAMILY, request)).isTrue();
        assertThat(legacy.getSessionFamilyId()).isEqualTo(FAMILY);
        verify(jobs).redactForSubscriptionSnapshot(9L, previousVersion);
        assertThat(service.restoreLegacySubscription(7L, FAMILY, request)).isFalse();
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void restoresAnInactiveBindingButNeverTakesAnActiveFamily(boolean previousActive) {
        User owner = mock(User.class);
        when(owner.getUserId()).thenReturn(7L);
        UUID previousFamily = UUID.randomUUID();
        PushSubscriptionRequest request = request("https://push.example/expired");
        PushSubscription prior = PushSubscription.builder().user(owner).endpoint(request.getEndpoint())
                .sessionFamilyId(previousFamily).auth(request.getKeys().getAuth()).p256dh(request.getKeys().getP256dh()).build();
        when(repository.hasRestorableRegistration(eq(7L), eq(request.getEndpoint()), any())).thenReturn(true);
        when(userResolver.resolveForUpdate(7L)).thenReturn(owner);
        when(repository.findByEndpoint(request.getEndpoint())).thenReturn(Optional.of(prior));
        when(refreshTokens.existsBySessionFamilyIdAndUser_UserIdAndIsRevokedFalseAndExpiresAtGreaterThanEqual(
                eq(previousFamily), eq(7L), any())).thenReturn(previousActive);

        assertThat(service.restoreLegacySubscription(7L, FAMILY, request)).isEqualTo(!previousActive);
        assertThat(prior.getSessionFamilyId()).isEqualTo(previousActive ? previousFamily : FAMILY);
    }

    @Test
    void legacyRestoreNeverCreatesOrTransfersAnEndpoint() {
        PushSubscriptionRequest request = request("https://push.example/missing");
        assertThat(service.restoreLegacySubscription(7L, FAMILY, request)).isFalse();
        verify(repository, never()).saveAndFlush(any());
        verifyNoInteractions(userResolver, jobs);
    }

    @Test
    void staleUnsubscribeLeavesTheNewFamilyItsDeliveriesAndPreferencesUntouched() {
        User user = mock(User.class);
        when(user.getUserId()).thenReturn(9L);
        when(userResolver.resolveForUpdate(9L)).thenReturn(user);
        PushSubscriptionRequest request = request("https://push.example/rebound");
        UUID newFamily = UUID.randomUUID();
        PushSubscription rebound = PushSubscription.builder().user(user).sessionFamilyId(newFamily).build();
        when(repository.findByEndpoint(request.getEndpoint())).thenReturn(Optional.of(rebound));

        service.unsubscribe(9L, FAMILY, request);

        assertEquals(newFamily, rebound.getSessionFamilyId());
        verify(repository, never()).delete(any());
        verifyNoInteractions(jobs, settingsService);
    }

    @Test
    void unsubscribeIgnoresAnAlreadyRemovedSubscription() {
        User user = mock(User.class);
        PushSubscriptionRequest request = request("https://push.example/removed");
        when(userResolver.resolveForUpdate(9L)).thenReturn(user);
        when(repository.findByEndpoint(request.getEndpoint())).thenReturn(Optional.empty());

        service.unsubscribe(9L, FAMILY, request);

        verify(repository, never()).delete(any());
        verifyNoInteractions(jobs, settingsService);
    }

    @Test
    void unsubscribeIgnoresASubscriptionOwnedByAnotherUser() {
        User user = mock(User.class);
        User owner = mock(User.class);
        when(owner.getUserId()).thenReturn(10L);
        when(userResolver.resolveForUpdate(9L)).thenReturn(user);
        PushSubscriptionRequest request = request("https://push.example/other-owner");
        PushSubscription subscription = PushSubscription.builder().user(owner).sessionFamilyId(FAMILY).build();
        when(repository.findByEndpoint(request.getEndpoint())).thenReturn(Optional.of(subscription));

        service.unsubscribe(9L, FAMILY, request);

        verify(repository, never()).delete(any());
        verifyNoInteractions(jobs, settingsService);
    }

    @Test
    void unsubscribeReflectsWhetherAnotherSubscriptionRemains() {
        User user = mock(User.class);
        PushSubscriptionRequest request = request("https://push.example/remove");
        when(userResolver.resolveForUpdate(9L)).thenReturn(user);
        when(repository.existsByUser_UserId(9L)).thenReturn(true);

        PushSubscription subscription = PushSubscription.builder().user(user).sessionFamilyId(FAMILY).build();
        when(user.getUserId()).thenReturn(9L);
        when(repository.findByEndpoint(request.getEndpoint())).thenReturn(Optional.of(subscription));
        service.unsubscribe(9L, FAMILY, request);

        verify(repository).lockEndpoint(request.getEndpoint());
        verify(userResolver).resolveForUpdate(9L);
        verify(repository).delete(subscription);
        verify(repository).flush();
        verify(settingsService).setPushEnabledForLockedUser(user, true);
        verify(settingsService, never()).setPushEnabledForLockedUser(user, false);
    }

    @Test
    void unsubscribeAllDeletesSubscriptionsAndDisablesPushUnderUserLock() {
        User user = mock(User.class);
        when(userResolver.resolveForUpdate(9L)).thenReturn(user);
        when(repository.deleteAllByUserId(9L)).thenReturn(3);

        assertEquals(3, service.unsubscribeAll(9L));

        var order = org.mockito.Mockito.inOrder(userResolver, repository, settingsService);
        order.verify(userResolver).resolveForUpdate(9L);
        verify(jobs).redactForReceiver(9L);
        order.verify(repository).deleteAllByUserId(9L);
        order.verify(repository).flush();
        order.verify(settingsService).setPushEnabledForLockedUser(user, false);
    }

    private static PushSubscriptionRequest request(String endpoint) {
        PushSubscriptionRequest.Keys keys = new PushSubscriptionRequest.Keys();
        byte[] publicKey = HexFormat.of().parseHex(
                "046b17d1f2e12c4247f8bce6e563a440f277037d812deb33a0f4a13945d898c296"
                        + "4fe342e2fe1a7f9b8ee7eb4a7c0f9e162bce33576b315ececbb6406837bf51f5");
        keys.setP256dh(Base64.getUrlEncoder().withoutPadding().encodeToString(publicKey));
        keys.setAuth(Base64.getUrlEncoder().withoutPadding().encodeToString(new byte[16]));
        PushSubscriptionRequest request = new PushSubscriptionRequest();
        request.setEndpoint(endpoint);
        request.setKeys(keys);
        request.setUserAgent("browser");
        return request;
    }
}
