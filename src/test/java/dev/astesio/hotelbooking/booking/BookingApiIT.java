package dev.astesio.hotelbooking.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.astesio.hotelbooking.IntegrationTest;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** HTTP in, real Postgres underneath: controller, validation, transactions and SQL together. */
class BookingApiIT extends IntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    private final LocalDate in = LocalDate.now().plusDays(20);

    @Test
    void createsBookingAndTakesOneRoomPerNight() throws Exception {
        long roomType = newRoomType(3, in, 5);

        book(UUID.randomUUID().toString(), body(roomType, "Ana", in, in.plusDays(2)))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", startsWith("/bookings/")))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.nights").value(2));

        assertThat(available(roomType, in)).isEqualTo(2);
        assertThat(available(roomType, in.plusDays(1))).isEqualTo(2);
        assertThat(available(roomType, in.plusDays(2))).isEqualTo(3); // check-out day is not a night
    }

    @Test
    void sameKeyAndBodyReturnsTheSameBookingWithoutTakingAnotherRoom() throws Exception {
        long roomType = newRoomType(3, in, 2);
        String key = UUID.randomUUID().toString();
        Map<String, Object> body = body(roomType, "Ana", in, in.plusDays(1));

        long firstId = idOf(book(key, body).andExpect(status().isCreated()));
        long secondId = idOf(book(key, body)
                .andExpect(status().isOk())
                .andExpect(header().string("Idempotent-Replayed", "true")));

        assertThat(secondId).isEqualTo(firstId);
        assertThat(available(roomType, in)).isEqualTo(2);
        assertThat(bookingCount(roomType)).isEqualTo(1);
    }

    @Test
    void sameKeyWithDifferentBodyIsRejected() throws Exception {
        long roomType = newRoomType(3, in, 3);
        String key = UUID.randomUUID().toString();

        book(key, body(roomType, "Ana", in, in.plusDays(1))).andExpect(status().isCreated());
        book(key, body(roomType, "Ana", in, in.plusDays(2)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.title").value("IdempotencyKeyReused"));
    }

    @Test
    void requestWithoutIdempotencyKeyIsRejected() throws Exception {
        mvc.perform(post("/bookings").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(body(1L, "Ana", in, in.plusDays(1)))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void invalidBodyReturnsEveryFieldError() throws Exception {
        book(UUID.randomUUID().toString(), body(1L, "", in, in.minusDays(1)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("ValidationFailed"))
                .andExpect(jsonPath("$.errors", hasItem(startsWith("guestName"))))
                .andExpect(jsonPath("$.errors", hasItem(startsWith("stayValid"))));
    }

    @Test
    void blankIdempotencyKeyIsRejected() throws Exception {
        book(" ", body(1L, "Ana", in, in.plusDays(1)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors", hasItem(startsWith("idempotencyKey"))));
    }

    @Test
    void unknownRoomTypeIsNotFound() throws Exception {
        book(UUID.randomUUID().toString(), body(999_999L, "Ana", in, in.plusDays(1)))
                .andExpect(status().isNotFound());
    }

    @Test
    void soldOutMiddleNightFailsAndGivesBackTheOtherNights() throws Exception {
        long roomType = newRoomType(1, in, 3);
        jdbc.update("update inventory set available = 0 where room_type_id = ? and stay_date = ?",
                roomType, in.plusDays(1));

        book(UUID.randomUUID().toString(), body(roomType, "Ana", in, in.plusDays(3)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("NoAvailability"));

        // The UPDATE took nights 1 and 3 before we saw the count; the rollback gave them back.
        assertThat(available(roomType, in)).isEqualTo(1);
        assertThat(available(roomType, in.plusDays(2))).isEqualTo(1);
        assertThat(bookingCount(roomType)).isZero();
    }

    @Test
    void confirmWritesOutboxEventAndCannotConfirmTwice() throws Exception {
        long roomType = newRoomType(2, in, 1);
        long id = idOf(book(UUID.randomUUID().toString(), body(roomType, "Ana", in, in.plusDays(1))));

        mvc.perform(post("/bookings/{id}/confirm", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"));
        mvc.perform(post("/bookings/{id}/confirm", id))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("InvalidStatusTransition"));

        assertThat(jdbc.queryForList("select event_type from outbox_event where aggregate_id = ?",
                String.class, String.valueOf(id))).containsExactly("BookingConfirmed");
    }

    @Test
    void cancelGivesTheRoomBack() throws Exception {
        long roomType = newRoomType(1, in, 1);
        long id = idOf(book(UUID.randomUUID().toString(), body(roomType, "Ana", in, in.plusDays(1))));
        assertThat(available(roomType, in)).isZero();

        mvc.perform(post("/bookings/{id}/cancel", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        assertThat(available(roomType, in)).isEqualTo(1);
        mvc.perform(get("/bookings/{id}", id)).andExpect(jsonPath("$.status").value("CANCELLED"));
    }

    @Test
    void availabilityShowsTheLowestNightAndZeroWhenANightHasNoInventory() throws Exception {
        LocalDate farIn = LocalDate.now().plusDays(400); // beyond the seed data
        long roomType = newRoomType(4, farIn, 2);
        jdbc.update("update inventory set available = 1 where room_type_id = ? and stay_date = ?",
                roomType, farIn.plusDays(1));

        mvc.perform(get("/hotels/{id}/availability", HOTEL_ID)
                        .param("checkIn", farIn.toString()).param("checkOut", farIn.plusDays(2).toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rooms[?(@.roomTypeId == %d)].available", roomType).value(1));

        mvc.perform(get("/hotels/{id}/availability", HOTEL_ID)
                        .param("checkIn", farIn.toString()).param("checkOut", farIn.plusDays(3).toString()))
                .andExpect(jsonPath("$.rooms[?(@.roomTypeId == %d)].available", roomType).value(0));
    }

    @Test
    void availabilityRejectsInvalidStay() throws Exception {
        mvc.perform(get("/hotels/{id}/availability", HOTEL_ID)
                        .param("checkIn", in.toString()).param("checkOut", in.toString()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("InvalidStay"));
    }

    private ResultActions book(String key, Map<String, Object> body) throws Exception {
        return mvc.perform(post("/bookings")
                .header("Idempotency-Key", key)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body)));
    }

    private long idOf(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsString()).get("id").asLong();
    }

    private static Map<String, Object> body(long roomTypeId, String guest, LocalDate checkIn, LocalDate checkOut) {
        return Map.of("roomTypeId", roomTypeId, "guestName", guest,
                "checkIn", checkIn.toString(), "checkOut", checkOut.toString());
    }
}
