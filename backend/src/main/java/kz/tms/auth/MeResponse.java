package kz.tms.auth;

import kz.tms.user.Role;
import kz.tms.user.User;

/** Client fields are filled only for role CLIENT; the address and the phone are defaults for a new order. */
public record MeResponse(Long id, String email, String fullName, Role role, Long clientId, String clientName,
                         String clientPickupAddress, String clientContactPhone) {

    static MeResponse of(User user) {
        var client = user.getClient();
        return new MeResponse(user.getId(), user.getEmail(), user.getFullName(), user.getRole(),
                client == null ? null : client.getId(),
                client == null ? null : client.getName(),
                client == null ? null : client.getDefaultPickupAddress(),
                client == null ? null : client.getContactPhone());
    }
}
