package kz.tms.order;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** Public: the recipient has no account, the random token in the link is the only key. */
@RestController
public class TrackingController {

    private final OrderService orderService;

    public TrackingController(OrderService orderService) {
        this.orderService = orderService;
    }

    /** The token is a String, so that a malformed one gives the same 404 as an unknown one. */
    @GetMapping("/api/track/{token}")
    public TrackedOrder track(@PathVariable String token) {
        return orderService.track(token);
    }
}
