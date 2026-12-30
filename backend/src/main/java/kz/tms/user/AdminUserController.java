package kz.tms.user;

import jakarta.validation.Valid;
import kz.tms.auth.AuthUser;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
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
@RequestMapping("/api/admin/users")
public class AdminUserController {

    private final AdminUserService service;

    public AdminUserController(AdminUserService service) {
        this.service = service;
    }

    @GetMapping
    public List<UserView> list() {
        return service.list();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public UserView create(@RequestBody UserRequest body) {
        return service.create(body);
    }

    @PutMapping("/{id}")
    public UserView update(@AuthenticationPrincipal AuthUser actor, @PathVariable Long id,
                           @RequestBody UserRequest body) {
        return service.update(actor, id, body);
    }

    @PostMapping("/{id}/block")
    public UserView block(@AuthenticationPrincipal AuthUser actor, @PathVariable Long id) {
        return service.block(actor, id);
    }

    @PostMapping("/{id}/unblock")
    public UserView unblock(@PathVariable Long id) {
        return service.unblock(id);
    }

    @PostMapping("/{id}/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void resetPassword(@PathVariable Long id, @Valid @RequestBody ResetPasswordRequest body) {
        service.resetPassword(id, body.password());
    }
}
