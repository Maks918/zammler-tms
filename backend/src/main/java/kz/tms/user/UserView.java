package kz.tms.user;

import java.time.Instant;

/** User as the administrator sees it, without the password hash. ordersInHand: parcels a courier has now. */
public record UserView(Long id, String email, String fullName, String phone, Role role,
                       Long clientId, String clientName, boolean active, Instant createdAt, long ordersInHand) {

    static UserView of(User user, long ordersInHand) {
        var client = user.getClient();
        return new UserView(user.getId(), user.getEmail(), user.getFullName(), user.getPhone(), user.getRole(),
                client == null ? null : client.getId(), client == null ? null : client.getName(),
                user.isActive(), user.getCreatedAt(), ordersInHand);
    }
}
