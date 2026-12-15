package com.weedrice.whiteboard.domain.admin.service;

import com.weedrice.whiteboard.domain.auth.dto.TokenResponse;
import com.weedrice.whiteboard.domain.auth.service.LoginAccountEligibilityService;
import com.weedrice.whiteboard.domain.auth.service.LoginClientMetadata;
import com.weedrice.whiteboard.domain.auth.service.RefreshTokenLifecycleService;
import com.weedrice.whiteboard.domain.auth.service.SessionTokenService;
import com.weedrice.whiteboard.domain.auth.service.TokenHashService;
import com.weedrice.whiteboard.domain.moderation.service.ModerationAuditLogService;
import com.weedrice.whiteboard.domain.notification.service.NotificationAccessInvalidationService;
import com.weedrice.whiteboard.domain.sanction.service.SanctionPolicyService;
import com.weedrice.whiteboard.domain.user.entity.Role;
import com.weedrice.whiteboard.domain.user.entity.User;
import com.weedrice.whiteboard.domain.user.repository.UserRepository;
import com.weedrice.whiteboard.domain.user.service.UserReadableResolver;
import com.weedrice.whiteboard.global.config.QuerydslConfig;
import com.weedrice.whiteboard.global.config.TimeConfig;
import com.weedrice.whiteboard.global.exception.BusinessException;
import com.weedrice.whiteboard.global.exception.ErrorCode;
import com.weedrice.whiteboard.global.security.CustomUserDetailsService;
import com.weedrice.whiteboard.global.security.JwtTokenProvider;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Encoders;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;

@DataJpaTest(properties = {"jwt.expiration=600000", "jwt.refresh-token.expiration=3600000"})
@Import({QuerydslConfig.class, TimeConfig.class, SuperAdminService.class, UserReadableResolver.class,
        SessionTokenService.class, RefreshTokenLifecycleService.class, LoginAccountEligibilityService.class,
        TokenHashService.class, JwtTokenProvider.class, CustomUserDetailsService.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@WithMockUser(roles = Role.SUPER_ADMIN)
class SuperAdminSessionPersistenceTest {

    @Autowired private SuperAdminService admins;
    @Autowired private UserRepository users;
    @Autowired private SessionTokenService sessions;
    @Autowired private JwtTokenProvider jwt;
    @Autowired private CustomUserDetailsService userDetails;
    @Autowired private TransactionTemplate transactions;

    @MockitoBean private OperationalPrivilegeRevocationGuard privilegeRevocationGuard;
    @MockitoBean private ModerationAuditLogService auditLog;
    @MockitoBean private SanctionPolicyService sanctions;
    @MockitoBean private NotificationAccessInvalidationService notifications;

    @DynamicPropertySource
    static void jwtProperties(DynamicPropertyRegistry registry) {
        String key = Encoders.BASE64.encode(Jwts.SIG.HS256.key().build().getEncoded());
        registry.add("jwt.secret", () -> key);
    }

    @Test
    void grantEndsAllPreviousSessionsOnlyForThePromotedAccountAndAllowsFreshSignIn() {
        User actor = saveUser("grantActor", true);
        User target = saveUser("grantTarget", false);
        TokenResponse actorSession = issueSession(actor);
        TokenResponse first = issueSession(target);
        TokenResponse second = issueSession(target);
        assertThat(jwt.authenticate(first.getAccessToken()).getAuthorities())
                .extracting(GrantedAuthority::getAuthority).doesNotContain(Role.ROLE_SUPER_ADMIN);

        admins.createSuperAdmin(target.getLoginId(), actor.getUserId(), "approved");

        verify(notifications).disconnectUserAfterCommit(target.getUserId());
        assertThat(assertThrows(BusinessException.class, () -> jwt.authenticate(first.getAccessToken()))
                .getErrorCode()).isEqualTo(ErrorCode.UNAUTHORIZED);
        for (TokenResponse previous : new TokenResponse[]{first, second}) {
            assertThat(assertThrows(BusinessException.class, () -> sessions.refresh(previous.getRefreshToken()))
                    .getErrorCode()).isEqualTo(ErrorCode.INVALID_REFRESH_TOKEN);
        }
        assertThat(jwt.authenticate(actorSession.getAccessToken()).isAuthenticated()).isTrue();
        TokenResponse fresh = issueSession(target);
        assertThat(jwt.authenticate(fresh.getAccessToken()).getAuthorities())
                .extracting(GrantedAuthority::getAuthority).contains(Role.ROLE_SUPER_ADMIN);
    }

    @Test
    void rolledBackGrantKeepsExistingSessionAtItsOriginalPrivilegeLevel() {
        User actor = saveUser("rollbackActor", true);
        User target = saveUser("rollbackTarget", false);
        TokenResponse previous = issueSession(target);

        transactions.executeWithoutResult(status -> {
            admins.createSuperAdmin(target.getLoginId(), actor.getUserId(), "approved");
            status.setRollbackOnly();
        });

        TokenResponse renewed = sessions.refresh(previous.getRefreshToken());
        assertThat(jwt.authenticate(renewed.getAccessToken()).getAuthorities())
                .extracting(GrantedAuthority::getAuthority).doesNotContain(Role.ROLE_SUPER_ADMIN);
    }

    private User saveUser(String loginId, boolean superAdmin) {
        User user = User.builder().loginId(loginId).displayName(loginId)
                .email(loginId + "@example.test").password(UUID.randomUUID().toString()).build();
        if (superAdmin) {
            user.grantSuperAdminRole();
        }
        return users.saveAndFlush(user);
    }

    private TokenResponse issueSession(User user) {
        var principal = userDetails.loadUserByUsername(user.getLoginId());
        var authentication = UsernamePasswordAuthenticationToken.authenticated(
                principal, null, principal.getAuthorities());
        return sessions.issueTokens(authentication, user, LoginClientMetadata.empty());
    }
}
