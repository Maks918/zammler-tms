package kz.tms.order;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import kz.tms.auth.AuthUser;
import kz.tms.common.PageResponse;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

/** Orders for clients and dispatchers. */
@RestController
@RequestMapping("/api/orders")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public OrderDetails create(@AuthenticationPrincipal AuthUser user, @RequestBody CreateOrderRequest body) {
        return orderService.create(user, body);
    }

    @GetMapping
    public PageResponse<OrderListItem> list(
            @AuthenticationPrincipal AuthUser user,
            @RequestParam(required = false) OrderStatus status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) Long clientId,
            @RequestParam(required = false) Long courierId,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") @Min(0) @Max(1_000_000) int page,
            @RequestParam(defaultValue = "50") @Min(1) @Max(200) int size) {
        return orderService.list(user, new OrderFilter(status, date, clientId, courierId, search), page, size);
    }

    @GetMapping("/{id}")
    public OrderDetails get(@AuthenticationPrincipal AuthUser user, @PathVariable Long id) {
        return orderService.get(user, id);
    }

    @PostMapping("/{id}/assign")
    public OrderDetails assign(@AuthenticationPrincipal AuthUser user, @PathVariable Long id,
                               @RequestBody OrderActionRequest.Assign body) {
        return orderService.assign(user, id, body);
    }

    @PostMapping("/{id}/unassign")
    public OrderDetails unassign(@AuthenticationPrincipal AuthUser user, @PathVariable Long id,
                                 @RequestBody OrderActionRequest.Plain body) {
        return orderService.unassign(user, id, body);
    }

    @PostMapping("/{id}/cancel")
    public OrderDetails cancel(@AuthenticationPrincipal AuthUser user, @PathVariable Long id,
                               @RequestBody OrderActionRequest.Cancel body) {
        return orderService.cancel(user, id, body);
    }

    @PostMapping("/{id}/retry")
    public OrderDetails retry(@AuthenticationPrincipal AuthUser user, @PathVariable Long id,
                              @RequestBody OrderActionRequest.Retry body) {
        return orderService.retry(user, id, body);
    }

    @PostMapping("/{id}/return")
    public OrderDetails startReturn(@AuthenticationPrincipal AuthUser user, @PathVariable Long id,
                                    @RequestBody OrderActionRequest.Plain body) {
        return orderService.startReturn(user, id, body);
    }

    @PostMapping("/{id}/reset-code-attempts")
    public OrderDetails resetCodeAttempts(@AuthenticationPrincipal AuthUser user, @PathVariable Long id,
                                          @RequestBody OrderActionRequest.Plain body) {
        return orderService.resetCodeAttempts(user, id, body);
    }
}
