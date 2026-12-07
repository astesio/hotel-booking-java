package dev.astesio.hotelbooking.booking;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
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

@Tag(name = "Bookings")
@RestController
@RequestMapping("/bookings")
class BookingController {

  private final BookingService service;

  BookingController(BookingService service) {
    this.service = service;
  }

  @Operation(summary = "Create a booking",
      description = "Takes one room on every night. Sending the same Idempotency-Key and body again "
          + "returns the original booking.")
  @ApiResponse(responseCode = "201", description = "Created as PENDING")
  @ApiResponse(responseCode = "200", description = "Replay: this key already created this booking")
  @ApiResponse(responseCode = "400", description = "Invalid body or Idempotency-Key", content = @Content)
  @ApiResponse(responseCode = "404", description = "Room type not found", content = @Content)
  @ApiResponse(responseCode = "409", description = "At least one night is sold out", content = @Content)
  @ApiResponse(responseCode = "422", description = "Key already used with a different body", content = @Content)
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

  @Operation(summary = "Get a booking")
  @ApiResponse(responseCode = "200")
  @ApiResponse(responseCode = "404", description = "Booking not found", content = @Content)
  @GetMapping("/{id}")
  BookingResponse get(@PathVariable Long id) {
    return service.get(id);
  }

  @Operation(summary = "Confirm a PENDING booking", description = "Writes BookingConfirmed to the outbox.")
  @ApiResponse(responseCode = "200")
  @ApiResponse(responseCode = "404", description = "Booking not found", content = @Content)
  @ApiResponse(responseCode = "409", description = "Booking is not PENDING, or changed at the same time", content = @Content)
  @PostMapping("/{id}/confirm")
  BookingResponse confirm(@PathVariable Long id) {
    return service.confirm(id);
  }

  @Operation(summary = "Cancel a booking", description = "Gives the nights back and writes BookingCancelled to the outbox.")
  @ApiResponse(responseCode = "200")
  @ApiResponse(responseCode = "404", description = "Booking not found", content = @Content)
  @ApiResponse(responseCode = "409", description = "Already cancelled, or changed at the same time", content = @Content)
  @PostMapping("/{id}/cancel")
  BookingResponse cancel(@PathVariable Long id) {
    return service.cancel(id);
  }
}
