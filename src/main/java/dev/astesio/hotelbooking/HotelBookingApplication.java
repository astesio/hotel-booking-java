package dev.astesio.hotelbooking;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Info;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@OpenAPIDefinition(info = @Info(
    title = "Hotel Booking API",
    version = "1.0",
    description = "Idempotent bookings, last-room concurrency and a transactional outbox."))
@EnableScheduling
public class HotelBookingApplication {

  public static void main(String[] args) {
    SpringApplication.run(HotelBookingApplication.class, args);
  }
}
