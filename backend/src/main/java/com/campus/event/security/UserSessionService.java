package com.campus.event.security;

import org.springframework.security.core.session.SessionInformation;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Expires sessions registered by {@link org.springframework.security.web.authentication.session.RegisterSessionAuthenticationStrategy}.
 * Used when an administrator disables an account or resets its password, and when
 * a user changes their own password. The server runs as a single instance, so the
 * in-memory registry is the source of truth for active sessions.
 */
@Component
public class UserSessionService {

    private final SessionRegistry sessionRegistry;

    public UserSessionService(SessionRegistry sessionRegistry) {
        this.sessionRegistry = sessionRegistry;
    }

    public void expireAllSessions(long userId) {
        expire(userId, null);
    }

    public void expireOtherSessions(long userId, String keepSessionId) {
        expire(userId, keepSessionId);
    }

    private void expire(long userId, String keepSessionId) {
        List<Object> principals = new ArrayList<>(sessionRegistry.getAllPrincipals());
        for (Object principal : principals) {
            if (!(principal instanceof UserPrincipal user) || user.getId() != userId) {
                continue;
            }
            for (SessionInformation information : sessionRegistry.getAllSessions(principal, false)) {
                if (keepSessionId != null && keepSessionId.equals(information.getSessionId())) {
                    continue;
                }
                information.expireNow();
            }
        }
    }
}
