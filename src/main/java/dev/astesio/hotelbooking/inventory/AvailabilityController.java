package dev.astesio.hotelbooking.inventory;

import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
class AvailabilityController {

    private final AvailabilityService service;

    AvailabilityController(AvailabilityService service) {
        this.service = service;
    }

    @GetMapping("/hotels/{hotelId}/availability")
    AvailabilityResponse availability(
            @PathVariable Long hotelId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkIn,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkOut) {
        return service.find(hotelId, checkIn, checkOut);
    }
}
