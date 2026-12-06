package com.tedri.assetmanager.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

public final class SecurityUtils {
    private SecurityUtils() {
    }

    public static LoginUser currentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof LoginUser loginUser)) {
            return null;
        }
        return loginUser;
    }

    public static String currentUsernameOrSystem() {
        LoginUser user = currentUser();
        return user == null ? "system" : user.getUsername();
    }

    public static boolean isAdmin() {
        LoginUser user = currentUser();
        return user != null && "admin".equals(user.getRole());
    }

    public static void requireAdmin() {
        if (!isAdmin()) {
            throw new com.tedri.assetmanager.common.BusinessException(
                    com.tedri.assetmanager.common.ErrorCode.FORBIDDEN);
        }
    }
}
