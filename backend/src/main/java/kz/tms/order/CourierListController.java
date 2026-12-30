package kz.tms.order;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Couriers for the dispatcher. Access is limited in SecurityConfig. */
@RestController
public class CourierListController {

    private final CourierService courierService;

    public CourierListController(CourierService courierService) {
        this.courierService = courierService;
    }

    @GetMapping("/api/couriers")
    public List<CourierLoad> couriers() {
        return courierService.activeCouriers();
    }
}
