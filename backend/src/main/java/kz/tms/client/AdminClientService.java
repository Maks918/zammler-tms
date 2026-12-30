package kz.tms.client;

import kz.tms.common.ApiError.FieldError;
import kz.tms.common.ApiException;
import kz.tms.common.FormChecks;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

@Service
public class AdminClientService {

    private final ClientRepository clients;
    private final Clock clock;

    public AdminClientService(ClientRepository clients, Clock clock) {
        this.clients = clients;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<ClientView> list() {
        return clients.findAllByOrderByName().stream().map(ClientView::of).toList();
    }

    @Transactional
    public ClientView create(ClientRequest request) {
        Client client = new Client();
        client.setCreatedAt(clock.instant().truncatedTo(ChronoUnit.MICROS));
        return save(client, request);
    }

    @Transactional
    public ClientView update(Long id, ClientRequest request) {
        return save(clients.findById(id).orElseThrow(() ->
                new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Клиент не найден")), request);
    }

    private ClientView save(Client client, ClientRequest request) {
        List<FieldError> errors = new ArrayList<>();
        String name = FormChecks.required("name", request.name(), 200, "Укажите название", errors);
        String phone = FormChecks.optionalPhone("contactPhone", request.contactPhone(), errors);
        String address = FormChecks.optional("defaultPickupAddress", request.defaultPickupAddress(), 500, errors);
        FormChecks.failIfAny(errors);

        client.setName(name);
        client.setContactPhone(phone);
        client.setDefaultPickupAddress(address);
        try {
            return ClientView.of(clients.saveAndFlush(client));
        } catch (DataIntegrityViolationException e) {
            // uq_clients_name: the database decides, so two requests at once cannot both pass
            throw ApiException.invalidField("name", "Клиент с таким названием уже есть");
        }
    }
}
