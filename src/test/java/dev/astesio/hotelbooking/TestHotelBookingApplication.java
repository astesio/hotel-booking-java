package dev.astesio.hotelbooking;

import org.springframework.boot.SpringApplication;

/** Runs the app locally against a throwaway Postgres container: ./mvnw spring-boot:test-run */
public class TestHotelBookingApplication {

    public static void main(String[] args) {
        SpringApplication.from(HotelBookingApplication::main).with(TestcontainersConfiguration.class).run(args);
    }
}
