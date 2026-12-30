package kz.tms.client;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Access is limited in SecurityConfig: /api/admin/** is only for ADMIN. */
@RestController
@RequestMapping("/api/admin/clients")
public class AdminClientController {

    private final AdminClientService service;

    public AdminClientController(AdminClientService service) {
        this.service = service;
    }

    @GetMapping
    public List<ClientView> list() {
        return service.list();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ClientView create(@RequestBody ClientRequest body) {
        return service.create(body);
    }

    @PutMapping("/{id}")
    public ClientView update(@PathVariable Long id, @RequestBody ClientRequest body) {
        return service.update(id, body);
    }
}
