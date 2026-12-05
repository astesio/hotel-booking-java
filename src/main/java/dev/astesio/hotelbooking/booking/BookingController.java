package dev.astesio.hotelbooking.booking;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.net.URI;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/bookings")
class BookingController {

    private final BookingService service;

    BookingController(BookingService service) {
        this.service = service;
    }

    @PostMapping
    ResponseEntity<BookingResponse> create(
            @RequestHeader("Idempotency-Key") @NotBlank @Size(max = 100) String idempotencyKey,
            @Valid @RequestBody CreateBookingRequest request) {
        // Record patterns in a switch (Java 21): unpack the result and pick the status code.
        return switch (service.create(idempotencyKey, request)) {
            case BookingResult.Created(BookingResponse booking) ->
                    ResponseEntity.created(URI.create("/bookings/" + booking.id())).body(booking);
            case BookingResult.Replayed(BookingResponse booking) ->
                    ResponseEntity.ok().header("Idempotent-Replayed", "true").body(booking);
        };
    }

    @GetMapping("/{id}")
    BookingResponse get(@PathVariable Long id) {
        return service.get(id);
    }

    @PostMapping("/{id}/confirm")
    BookingResponse confirm(@PathVariable Long id) {
        return service.confirm(id);
    }

    @PostMapping("/{id}/cancel")
    BookingResponse cancel(@PathVariable Long id) {
        return service.cancel(id);
    }
}
