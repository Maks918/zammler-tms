package kz.tms.order;

import kz.tms.auth.AuthUser;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

/** The courier's own orders. */
@RestController
@RequestMapping("/api/courier/orders")
public class CourierOrderController {

    private final OrderService orderService;

    public CourierOrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    /** Without a date: today in Almaty. */
    @GetMapping
    public List<CourierOrder> list(
            @AuthenticationPrincipal AuthUser user,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return orderService.listForCourier(user, date);
    }

    @GetMapping("/{id}")
    public CourierOrder get(@AuthenticationPrincipal AuthUser user, @PathVariable Long id) {
        return orderService.getForCourier(user, id);
    }

    @PostMapping("/{id}/pickup")
    public CourierOrder pickup(@AuthenticationPrincipal AuthUser user, @PathVariable Long id,
                               @RequestBody OrderActionRequest.Plain body) {
        return orderService.pickup(user, id, body);
    }

    @PostMapping("/{id}/deliver")
    public CourierOrder deliver(@AuthenticationPrincipal AuthUser user, @PathVariable Long id,
                                @RequestBody OrderActionRequest.Deliver body) {
        return orderService.deliver(user, id, body);
    }

    @PostMapping("/{id}/fail")
    public CourierOrder fail(@AuthenticationPrincipal AuthUser user, @PathVariable Long id,
                             @RequestBody OrderActionRequest.Fail body) {
        return orderService.fail(user, id, body);
    }

    @PostMapping("/{id}/returned")
    public CourierOrder returned(@AuthenticationPrincipal AuthUser user, @PathVariable Long id,
                                 @RequestBody OrderActionRequest.Plain body) {
        return orderService.returned(user, id, body);
    }
}
