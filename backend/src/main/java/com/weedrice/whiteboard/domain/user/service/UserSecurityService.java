package com.weedrice.whiteboard.domain.user.service;

import com.weedrice.whiteboard.domain.auth.entity.VerificationPurpose;
import com.weedrice.whiteboard.domain.auth.repository.PasswordResetTokenRepository;
import com.weedrice.whiteboard.domain.auth.service.AccountUniquenessPolicy;
import com.weedrice.whiteboard.domain.auth.service.AuthEmailNormalizer;
import com.weedrice.whiteboard.domain.auth.service.LoginAccountRateLimiter;
import com.weedrice.whiteboard.domain.auth.service.RefreshTokenLifecycleService;
import com.weedrice.whiteboard.domain.auth.service.VerificationCodeService;
import com.weedrice.whiteboard.domain.user.entity.User;
import com.weedrice.whiteboard.domain.user.repository.UserRepository;
import com.weedrice.whiteboard.global.exception.BusinessException;
import com.weedrice.whiteboard.global.exception.ErrorCode;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class UserSecurityService {

    private static final int MAX_PASSWORD_LENGTH = 20;

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final PasswordHistoryPolicy passwordHistoryPolicy;
    private final RefreshTokenLifecycleService refreshTokenLifecycleService;
    private final PasswordResetTokenRepository passwordResetTokenRepository;
    private final VerificationCodeService verificationCodeService;
    private final AccountUniquenessPolicy accountUniquenessPolicy;
    private final EntityManager entityManager;
    private final UserWritableResolver userWritableResolver;
    private final LoginAccountRateLimiter loginAccountRateLimiter;

    @Transactional
    public void updatePassword(Long userId, String currentPassword, String newPassword) {
        validateCurrentPasswordInput(currentPassword);
        User user = userWritableResolver.resolveForUpdate(userId);

        requireMatchingPassword(user, currentPassword);

        passwordHistoryPolicy.validateNotRecentlyUsed(user, newPassword);
        String newPasswordHash = passwordHistoryPolicy.encode(newPassword);
        user.updatePassword(newPasswordHash);
        user.advanceSecurityVersion();
        passwordHistoryPolicy.record(user, newPasswordHash);

        passwordResetTokenRepository.invalidateAllUnusedTokens(user);
        refreshTokenLifecycleService.revokeActiveRefreshTokens(user);
    }

    private void requireMatchingPassword(User user, String currentPassword) {
        String loginId = user.getLoginId();
        loginAccountRateLimiter.assertAllowed(loginId);
        if (!passwordEncoder.matches(currentPassword, user.getPassword())) {
            loginAccountRateLimiter.recordFailure(loginId);
            throw new BusinessException(ErrorCode.INVALID_CURRENT_PASSWORD);
        }
        loginAccountRateLimiter.reset(loginId);
    }

    private void validateCurrentPasswordInput(String currentPassword) {
        if (currentPassword == null || currentPassword.isBlank()
                || currentPassword.length() > MAX_PASSWORD_LENGTH) {
            throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE);
        }
    }

    @Transactional
    public void verifyAndChangeEmail(Long userId, String email, String verificationTicket, String currentPassword) {
        User user = userWritableResolver.resolveForUpdate(userId);
        String normalizedEmail = AuthEmailNormalizer.normalize(email);
        String normalizedCurrentEmail = AuthEmailNormalizer.normalize(user.getEmail());

        verificationCodeService.validateVerificationTicket(
                normalizedEmail,
                VerificationPurpose.CHANGE_EMAIL,
                verificationTicket);

        boolean addressChanged = !normalizedCurrentEmail.equals(normalizedEmail);
        if (addressChanged) {
            validateCurrentPasswordInput(currentPassword);
            requireMatchingPassword(user, currentPassword);
            accountUniquenessPolicy.validateChangeEmailAvailable(normalizedEmail, user);
        }

        if (!user.getEmail().equals(normalizedEmail)) {
            user.updateEmail(normalizedEmail);
        }
        user.verifyEmail();

        try {
            userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException ex) {
            entityManager.clear();
            throw accountUniquenessPolicy.resolveChangeEmailConflict(normalizedEmail, user.getUserId(), ex);
        }
        if (addressChanged) {
            passwordResetTokenRepository.invalidateAllUnusedTokens(user);
        }
        verificationCodeService.consumeValidatedVerificationTicket(
                normalizedEmail,
                VerificationPurpose.CHANGE_EMAIL,
                verificationTicket);
    }

}
