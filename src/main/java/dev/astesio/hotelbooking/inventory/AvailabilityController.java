package dev.astesio.hotelbooking.inventory;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Availability")
@RestController
class AvailabilityController {

  private final AvailabilityService service;

  AvailabilityController(AvailabilityService service) {
    this.service = service;
  }

  @Operation(summary = "Rooms left in a hotel for a stay",
      description = "Shows the lowest availability across the nights, per room type.")
  @ApiResponse(responseCode = "200")
  @ApiResponse(responseCode = "400", description = "Invalid dates", content = @Content)
  @ApiResponse(responseCode = "404", description = "Hotel not found", content = @Content)
  @GetMapping("/hotels/{hotelId}/availability")
  AvailabilityResponse availability(
      @PathVariable Long hotelId,
      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkIn,
      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkOut) {
    return service.find(hotelId, checkIn, checkOut);
  }
}
