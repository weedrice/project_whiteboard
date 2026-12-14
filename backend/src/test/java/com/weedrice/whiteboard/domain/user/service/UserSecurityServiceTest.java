package com.weedrice.whiteboard.domain.user.service;

import com.weedrice.whiteboard.domain.auth.entity.VerificationPurpose;
import com.weedrice.whiteboard.domain.auth.repository.PasswordResetTokenRepository;
import com.weedrice.whiteboard.domain.auth.service.AccountUniquenessPolicy;
import com.weedrice.whiteboard.domain.auth.service.LoginAccountRateLimiter;
import com.weedrice.whiteboard.domain.auth.service.RefreshTokenLifecycleService;
import com.weedrice.whiteboard.domain.auth.service.VerificationCodeService;
import com.weedrice.whiteboard.domain.sanction.service.SanctionService;
import com.weedrice.whiteboard.domain.user.entity.PasswordHistory;
import com.weedrice.whiteboard.domain.user.entity.User;
import com.weedrice.whiteboard.domain.user.repository.PasswordHistoryRepository;
import com.weedrice.whiteboard.domain.user.repository.UserRepository;
import com.weedrice.whiteboard.global.exception.BusinessException;
import com.weedrice.whiteboard.global.exception.ErrorCode;
import com.weedrice.whiteboard.global.ratelimit.RateLimitConfig;
import com.weedrice.whiteboard.global.ratelimit.RateLimitExceededException;
import com.weedrice.whiteboard.global.ratelimit.RateLimitProperties;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserSecurityServiceTest {

    private UserSecurityService userSecurityService;
    private LoginAccountRateLimiter loginAccountRateLimiter;

    @Mock private UserRepository userRepository;
    @Mock private PasswordHistoryRepository passwordHistoryRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private RefreshTokenLifecycleService refreshTokenLifecycleService;
    @Mock private PasswordResetTokenRepository passwordResetTokenRepository;
    @Mock private SanctionService sanctionService;
    @Mock private VerificationCodeService verificationCodeService;
    @Mock private AccountUniquenessPolicy accountUniquenessPolicy;
    @Mock private EntityManager entityManager;

    @BeforeEach
    void setUp() {
        UserWritableResolver userWritableResolver = new UserWritableResolver(userRepository, sanctionService);
        PasswordHistoryPolicy passwordHistoryPolicy =
                new PasswordHistoryPolicy(passwordHistoryRepository, passwordEncoder);
        RateLimitProperties limits = new RateLimitProperties();
        limits.setAuthAccountLimit(1);
        loginAccountRateLimiter = new LoginAccountRateLimiter(new RateLimitConfig(limits), limits);
        userSecurityService = new UserSecurityService(
                userRepository,
                passwordEncoder,
                passwordHistoryPolicy,
                refreshTokenLifecycleService,
                passwordResetTokenRepository,
                verificationCodeService,
                accountUniquenessPolicy,
                entityManager,
                userWritableResolver,
                loginAccountRateLimiter);
    }

    @Test
    @DisplayName("updatePassword stores history and revokes refresh tokens")
    void updatePassword_success() {
        User user = User.builder().password("encodedOld").build();

        when(userRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("old", "encodedOld")).thenReturn(true);
        when(passwordEncoder.matches("new", "encodedOld")).thenReturn(false);
        when(passwordHistoryRepository.findTop4ByUserOrderByCreatedAtDescHistoryIdDesc(user)).thenReturn(Collections.emptyList());
        when(passwordEncoder.encode("new")).thenReturn("encodedNew");

        userSecurityService.updatePassword(1L, "old", "new");

        assertThat(user.getPassword()).isEqualTo("encodedNew");
        assertThat(user.getSecurityVersion()).isEqualTo(1L);
        verify(passwordHistoryRepository).save(any(PasswordHistory.class));
        verify(passwordResetTokenRepository).invalidateAllUnusedTokens(user);
        verify(refreshTokenLifecycleService).revokeActiveRefreshTokens(user);
    }

    @Test
    void updatePassword_rejectsOversizedCurrentPasswordBeforeLockAndEncoding() {
        assertThatThrownBy(() -> userSecurityService.updatePassword(1L, "a".repeat(21), "new-password"))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.INVALID_INPUT_VALUE);

        verify(userRepository, never()).findByIdForUpdate(any());
        verify(passwordEncoder, never()).matches(anyString(), anyString());
    }

    @Test
    @DisplayName("updatePassword rejects recently used passwords")
    void updatePassword_recentlyUsed() {
        User user = User.builder().password("encodedOld").build();
        PasswordHistory history = PasswordHistory.builder().passwordHash("encodedRecent").build();

        when(userRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("old", "encodedOld")).thenReturn(true);
        when(passwordEncoder.matches("new", "encodedOld")).thenReturn(false);
        when(passwordHistoryRepository.findTop4ByUserOrderByCreatedAtDescHistoryIdDesc(user)).thenReturn(List.of(history));
        when(passwordEncoder.matches("new", "encodedRecent")).thenReturn(true);

        assertThatThrownBy(() -> userSecurityService.updatePassword(1L, "old", "new"))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.PASSWORD_RECENTLY_USED);
        verify(passwordResetTokenRepository, never()).invalidateAllUnusedTokens(any());
    }

    @Test
    @DisplayName("verifyAndChangeEmail consumes ticket after email save succeeds")
    void verifyAndChangeEmail_consumesTicketAfterSaveSuccess() {
        User user = User.builder().email("current@example.com").password("encodedOld").build();
        when(passwordEncoder.matches("old", "encodedOld")).thenReturn(true);
        ReflectionTestUtils.setField(user, "userId", 1L);

        when(userRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(user));
        when(userRepository.saveAndFlush(user)).thenReturn(user);

        userSecurityService.verifyAndChangeEmail(1L, "next@example.com", "123456", "old");

        assertThat(user.getEmail()).isEqualTo("next@example.com");
        verify(passwordResetTokenRepository).invalidateAllUnusedTokens(user);
        var inOrder = inOrder(passwordEncoder, accountUniquenessPolicy, verificationCodeService, userRepository);
        inOrder.verify(verificationCodeService).validateVerificationTicket(
                "next@example.com",
                VerificationPurpose.CHANGE_EMAIL,
                "123456");
        inOrder.verify(passwordEncoder).matches("old", "encodedOld");
        inOrder.verify(accountUniquenessPolicy).validateChangeEmailAvailable("next@example.com", user);
        inOrder.verify(userRepository).saveAndFlush(user);
        inOrder.verify(verificationCodeService).consumeValidatedVerificationTicket(
                "next@example.com",
                VerificationPurpose.CHANGE_EMAIL,
                "123456");
    }

    @Test
    void emailChangeRequiresCurrentPasswordBeforeMutatingRecoveryCredentials() {
        User user = User.builder().email("current@example.com").password("encodedOld").build();
        when(userRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> userSecurityService.verifyAndChangeEmail(1L, "next@example.com", "ticket", null))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.INVALID_INPUT_VALUE);
        assertThatThrownBy(() -> userSecurityService.verifyAndChangeEmail(1L, "next@example.com", "ticket", "wrong"))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.INVALID_CURRENT_PASSWORD);

        assertThat(user.getEmail()).isEqualTo("current@example.com");
        verify(passwordResetTokenRepository, never()).invalidateAllUnusedTokens(any());
        verify(verificationCodeService, never()).consumeValidatedVerificationTicket(anyString(), any(), anyString());
    }

    @Test
    void invalidEmailTicketDoesNotCheckThePasswordOrConsumeTheAccountBudget() {
        User user = User.builder().loginId("tester").email("current@example.com").password("encodedOld").build();
        when(userRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(user));
        doThrow(new BusinessException(ErrorCode.EMAIL_NOT_VERIFIED)).when(verificationCodeService)
                .validateVerificationTicket("next@example.com", VerificationPurpose.CHANGE_EMAIL, "invalid");

        assertThatThrownBy(() -> userSecurityService.verifyAndChangeEmail(1L, "next@example.com", "invalid", "wrong"))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.EMAIL_NOT_VERIFIED);

        verify(passwordEncoder, never()).matches(anyString(), anyString());
        loginAccountRateLimiter.assertAllowed("tester");
    }

    @Test
    void emailPasswordFailureBlocksFurtherPasswordChecksForThatAccount() {
        User user = User.builder().loginId("tester").email("current@example.com").password("encodedOld").build();
        when(userRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> userSecurityService.verifyAndChangeEmail(1L, "next@example.com", "valid", "wrong"))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.INVALID_CURRENT_PASSWORD);
        assertThatThrownBy(() -> userSecurityService.verifyAndChangeEmail(1L, "next@example.com", "valid", "wrong"))
                .isInstanceOf(RateLimitExceededException.class);
        assertThatThrownBy(() -> userSecurityService.updatePassword(1L, "wrong", "new"))
                .isInstanceOf(RateLimitExceededException.class);
        assertThatThrownBy(() -> loginAccountRateLimiter.assertAllowed("tester"))
                .isInstanceOf(RateLimitExceededException.class);

        loginAccountRateLimiter.assertAllowed("another-user");
        verify(passwordEncoder).matches("wrong", "encodedOld");
        verify(verificationCodeService, never()).consumeValidatedVerificationTicket(anyString(), any(), anyString());
    }

    @Test
    void verifyingSameAddressKeepsExistingRecoveryCredentials() {
        User user = User.builder().email("Current@example.com").password("encodedOld").build();
        when(userRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(user));

        userSecurityService.verifyAndChangeEmail(1L, " current@example.com ", "ticket", null);

        assertThat(user.getIsEmailVerified()).isTrue();
        verify(verificationCodeService).consumeValidatedVerificationTicket(
                "current@example.com", VerificationPurpose.CHANGE_EMAIL, "ticket");
        verify(passwordEncoder, never()).matches(anyString(), anyString());
        verify(passwordResetTokenRepository, never()).invalidateAllUnusedTokens(any());
    }

    @Test
    @DisplayName("verifyAndChangeEmail normalizes email before validation, save, and ticket consumption")
    void verifyAndChangeEmail_normalizesEmail() {
        User user = User.builder().email("current@example.com").password("encodedOld").build();
        when(passwordEncoder.matches("old", "encodedOld")).thenReturn(true);
        ReflectionTestUtils.setField(user, "userId", 1L);

        when(userRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(user));
        when(userRepository.saveAndFlush(user)).thenReturn(user);

        userSecurityService.verifyAndChangeEmail(1L, " Next@Example.COM ", "123456", "old");

        assertThat(user.getEmail()).isEqualTo("next@example.com");
        verify(accountUniquenessPolicy).validateChangeEmailAvailable("next@example.com", user);
        verify(verificationCodeService).validateVerificationTicket(
                "next@example.com",
                VerificationPurpose.CHANGE_EMAIL,
                "123456");
        verify(verificationCodeService).consumeValidatedVerificationTicket(
                "next@example.com",
                VerificationPurpose.CHANGE_EMAIL,
                "123456");
    }

    @Test
    @DisplayName("verifyAndChangeEmail maps flush conflicts to duplicate email")
    void verifyAndChangeEmail_duplicateEmailOnFlush() {
        User user = User.builder().email("current@example.com").password("encodedOld").build();
        when(passwordEncoder.matches("old", "encodedOld")).thenReturn(true);
        ReflectionTestUtils.setField(user, "userId", 1L);

        when(userRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(user));
        when(userRepository.saveAndFlush(user)).thenThrow(new DataIntegrityViolationException("duplicate email"));
        when(accountUniquenessPolicy.resolveChangeEmailConflict(anyString(), any(), any(DataIntegrityViolationException.class)))
                .thenReturn(new BusinessException(ErrorCode.DUPLICATE_EMAIL));

        assertThatThrownBy(() -> userSecurityService.verifyAndChangeEmail(1L, "next@example.com", "123456", "old"))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.DUPLICATE_EMAIL);

        verify(entityManager).clear();
        verify(verificationCodeService).validateVerificationTicket(
                "next@example.com",
                VerificationPurpose.CHANGE_EMAIL,
                "123456");
        verify(verificationCodeService, never()).consumeValidatedVerificationTicket(
                anyString(),
                any(),
                anyString());
    }
}
