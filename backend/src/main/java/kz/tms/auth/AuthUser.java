package kz.tms.auth;

import kz.tms.user.Role;
import kz.tms.user.User;

import java.io.Serializable;

/** The logged-in user as seen by controllers (@AuthenticationPrincipal). */
public record AuthUser(Long id, Role role, Long clientId) implements Serializable {

    static AuthUser of(User user) {
        // getId() on a lazy proxy does not hit the database
        var client = user.getClient();
        return new AuthUser(user.getId(), user.getRole(), client == null ? null : client.getId());
    }
}
