package com.ems.security;

import com.ems.common.exception.ForbiddenOperationException;
import com.ems.common.exception.UnauthorizedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

@Service
public class CurrentUserService {

    public CustomUserDetails currentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof CustomUserDetails user)) {
            throw new UnauthorizedException("Authentication required");
        }
        return user;
    }

    public Long currentUserId() { return currentUser().getId(); }

    public Role currentRole() { return currentUser().getRole(); }

    public boolean isAdmin() { return currentRole() == Role.ADMIN; }

    public boolean isAdminOrHr() { return currentRole() == Role.ADMIN || currentRole() == Role.HR; }

    public void requireSelfOrAdminOrHr(Long targetUserId) {
        CustomUserDetails user = currentUser();
        if (user.getRole() != Role.ADMIN && user.getRole() != Role.HR && !user.getId().equals(targetUserId)) {
            throw new ForbiddenOperationException("You may only access your own information");
        }
    }
}
