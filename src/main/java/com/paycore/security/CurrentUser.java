package com.paycore.security;

import com.paycore.common.ApiException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import java.util.UUID;

public final class CurrentUser {
    private CurrentUser() {}
    public static UUID id() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getPrincipal()))
            throw ApiException.unauthorized("UNAUTHENTICATED", "Authentication is required");
        return UUID.fromString(auth.getName());
    }
}
