package kz.tms.client;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Clients for the dispatcher: a filter and defaults for a new order. Access is limited in SecurityConfig. */
@RestController
public class ClientController {

    public record ClientOption(Long id, String name, String contactPhone, String defaultPickupAddress) {
    }

    private final ClientRepository clients;

    public ClientController(ClientRepository clients) {
        this.clients = clients;
    }

    @GetMapping("/api/clients")
    public List<ClientOption> clients() {
        return clients.findAllByOrderByName().stream()
                .map(c -> new ClientOption(c.getId(), c.getName(), c.getContactPhone(), c.getDefaultPickupAddress()))
                .toList();
    }
}
