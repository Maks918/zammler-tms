package kz.tms.client;

import java.time.Instant;

/** Client as the administrator sees it. */
public record ClientView(Long id, String name, String contactPhone, String defaultPickupAddress, Instant createdAt) {

    static ClientView of(Client client) {
        return new ClientView(client.getId(), client.getName(), client.getContactPhone(),
                client.getDefaultPickupAddress(), client.getCreatedAt());
    }
}
