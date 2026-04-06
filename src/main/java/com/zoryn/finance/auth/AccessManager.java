package com.zoryn.finance.auth;

import com.sun.net.httpserver.HttpExchange;
import com.zoryn.finance.http.ApiException;
import com.zoryn.finance.model.User;
import com.zoryn.finance.model.UserRole;
import com.zoryn.finance.service.UserService;

public class AccessManager {
    private static final String USER_HEADER = "X-User-Id";

    private final UserService userService;

    public AccessManager(UserService userService) {
        this.userService = userService;
    }

    public User requireActor(HttpExchange exchange) {
        String userId = exchange.getRequestHeaders().getFirst(USER_HEADER);
        if (userId == null || userId.isBlank()) {
            throw new ApiException(401, "Request is missing the X-User-Id header.");
        }

        return userService.findActiveUserById(userId)
            .orElseThrow(() -> new ApiException(401, "No active user matches the supplied X-User-Id."));
    }

    public void requireAtLeast(User actor, UserRole minimumRole) {
        if (actor.getRole().ordinal() < minimumRole.ordinal()) {
            throw new ApiException(403, "The current role is not allowed to perform this action.");
        }
    }
}
