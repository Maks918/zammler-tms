package kz.tms.auth;

import kz.tms.user.Role;
import kz.tms.user.User;

/** clientId and clientName are filled only for role CLIENT. */
public record MeResponse(Long id, String email, String fullName, Role role, Long clientId, String clientName) {

    static MeResponse of(User user) {
        var client = user.getClient();
        return new MeResponse(user.getId(), user.getEmail(), user.getFullName(), user.getRole(),
                client == null ? null : client.getId(),
                client == null ? null : client.getName());
    }
}
