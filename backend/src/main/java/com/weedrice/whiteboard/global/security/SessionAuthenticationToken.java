package com.weedrice.whiteboard.global.security;

import com.weedrice.whiteboard.global.exception.BusinessException;
import com.weedrice.whiteboard.global.exception.ErrorCode;
import org.springframework.security.core.Authentication;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.UUID;

/**
 * Authentication for a user access token that remains bound to its refresh-token session family.
 */
public final class SessionAuthenticationToken extends UsernamePasswordAuthenticationToken {

    private final UUID sessionFamilyId;

    public SessionAuthenticationToken(
            UserDetails principal,
            Collection<? extends GrantedAuthority> authorities,
            UUID sessionFamilyId) {
        super(principal, null, authorities);
        if (sessionFamilyId == null) {
            throw new IllegalArgumentException("sessionFamilyId is required");
        }
        this.sessionFamilyId = sessionFamilyId;
    }

    public static UUID requireFamily(Long userId, Authentication authentication) {
        if (!(authentication instanceof SessionAuthenticationToken session)
                || !session.isAuthenticated()
                || !(session.getPrincipal() instanceof CustomUserDetails principal)
                || userId == null || !userId.equals(principal.getUserId())) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }
        return session.getSessionFamilyId();
    }

    public UUID getSessionFamilyId() {
        return sessionFamilyId;
    }
}
