package kz.tms.user;

import kz.tms.auth.AuthUser;
import kz.tms.auth.ValidPassword;
import kz.tms.client.Client;
import kz.tms.client.ClientRepository;
import kz.tms.common.ApiError.FieldError;
import kz.tms.common.ApiException;
import kz.tms.common.FormChecks;
import kz.tms.order.OrderRepository;
import kz.tms.order.OrderStatus;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** Accounts. Blocking and a new role work at once for open sessions too, see ActiveUserFilter. */
@Service
public class AdminUserService {

    private static final Pattern EMAIL = Pattern.compile("[^\\s@]+@[^\\s@]+\\.[^\\s@]+");
    /** The courier has the parcel, and only this courier can hand it over or return it. */
    private static final Set<OrderStatus> IN_HAND =
            EnumSet.of(OrderStatus.PICKED_UP, OrderStatus.DELIVERY_FAILED, OrderStatus.RETURNING);

    private final UserRepository users;
    private final ClientRepository clients;
    private final OrderRepository orders;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;

    public AdminUserService(UserRepository users, ClientRepository clients, OrderRepository orders,
                            PasswordEncoder passwordEncoder, Clock clock) {
        this.users = users;
        this.clients = clients;
        this.orders = orders;
        this.passwordEncoder = passwordEncoder;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<UserView> list() {
        Map<Long, Long> inHand = orders.countByCourier(IN_HAND).stream().collect(Collectors.toMap(
                OrderRepository.CourierCount::getCourierId, OrderRepository.CourierCount::getTotal));
        return users.findAllByOrderByFullNameAscIdAsc().stream()
                .map(user -> UserView.of(user, inHand.getOrDefault(user.getId(), 0L)))
                .toList();
    }

    @Transactional
    public UserView create(UserRequest request) {
        List<FieldError> errors = new ArrayList<>();
        if (!ValidPassword.Validator.isValid(request.password())) {
            errors.add(new FieldError("password", ValidPassword.MESSAGE));
        }
        User user = new User();
        user.setCreatedAt(clock.instant().truncatedTo(ChronoUnit.MICROS));
        fill(user, request, errors);
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        return save(user);
    }

    @Transactional
    public UserView update(AuthUser actor, Long id, UserRequest request) {
        User user = find(id);
        List<FieldError> errors = new ArrayList<>();
        if (request.role() != null && request.role() != user.getRole()) {
            if (id.equals(actor.id())) {
                errors.add(new FieldError("role", "Нельзя изменить свою роль"));
            } else if (inHand(id) > 0) {
                errors.add(new FieldError("role", "У курьера есть заказы на руках: " + inHand(id)
                        + ". Сначала их нужно завершить"));
            }
        }
        fill(user, request, errors);
        return save(user);
    }

    @Transactional
    public UserView block(AuthUser actor, Long id) {
        if (id.equals(actor.id())) {
            throw new ApiException(HttpStatus.CONFLICT, "SELF_BLOCK", "Нельзя заблокировать себя");
        }
        return setActive(id, false);
    }

    @Transactional
    public UserView unblock(Long id) {
        return setActive(id, true);
    }

    @Transactional
    public void resetPassword(Long id, String password) {
        find(id).setPasswordHash(passwordEncoder.encode(password));
    }

    private UserView setActive(Long id, boolean active) {
        User user = find(id);
        user.setActive(active);
        return UserView.of(user, inHand(id));
    }

    /** Fails with every error found, including those already in the list, and only then changes the user. */
    private void fill(User user, UserRequest request, List<FieldError> errors) {
        String email = FormChecks.required("email", request.email(), 200, "Укажите email", errors);
        if (email != null && !EMAIL.matcher(email).matches()) {
            errors.add(new FieldError("email", "Неверный email"));
        }
        String fullName = FormChecks.required("fullName", request.fullName(), 200, "Укажите имя", errors);
        String phone = FormChecks.optionalPhone("phone", request.phone(), errors);
        if (request.role() == null) {
            errors.add(new FieldError("role", "Выберите роль"));
        }
        Client client = client(request, errors);
        FormChecks.failIfAny(errors);

        user.setEmail(email.toLowerCase(Locale.ROOT));
        user.setFullName(fullName);
        user.setPhone(phone);
        user.setRole(request.role());
        user.setClient(client);
    }

    /** Required for role CLIENT, forbidden for the others. */
    private Client client(UserRequest request, List<FieldError> errors) {
        if (request.role() == Role.CLIENT) {
            Client client = request.clientId() == null ? null : clients.findById(request.clientId()).orElse(null);
            if (client == null) {
                errors.add(new FieldError("clientId", "Выберите клиента"));
            }
            return client;
        }
        if (request.role() != null && request.clientId() != null) {
            errors.add(new FieldError("clientId", "Клиент указывается только для роли «Клиент»"));
        }
        return null;
    }

    private UserView save(User user) {
        try {
            User saved = users.saveAndFlush(user);
            return UserView.of(saved, inHand(saved.getId()));
        } catch (DataIntegrityViolationException e) {
            // uq_users_email: the database decides, so two requests at once cannot both pass
            throw ApiException.invalidField("email", "Пользователь с таким email уже есть");
        }
    }

    private long inHand(Long userId) {
        return orders.countByCourierIdAndStatusIn(userId, IN_HAND);
    }

    private User find(Long id) {
        return users.findById(id).orElseThrow(() ->
                new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Пользователь не найден"));
    }
}
