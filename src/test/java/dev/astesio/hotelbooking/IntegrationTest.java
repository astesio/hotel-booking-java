package dev.astesio.hotelbooking;

import java.time.LocalDate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Base for integration tests. Each test creates its own room type, so tests never depend on
 * each other's data even though they share the database.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
public abstract class IntegrationTest {

    protected static final long HOTEL_ID = 1L; // from the V2 seed migration

    @Autowired
    protected JdbcTemplate jdbc;

    /** A new room type with {@code rooms} rooms on each of the {@code nights} nights starting at {@code from}. */
    protected long newRoomType(int rooms, LocalDate from, int nights) {
        Long id = jdbc.queryForObject(
                "insert into room_type (hotel_id, name, capacity) values (?, ?, 2) returning id",
                Long.class, HOTEL_ID, "Test room " + System.nanoTime());
        jdbc.update("""
                insert into inventory (room_type_id, stay_date, total, available)
                select ?, d::date, ?, ? from generate_series(?::date, ?::date, interval '1 day') d
                """, id, rooms, rooms, from, from.plusDays(nights - 1L));
        return id;
    }

    protected int available(long roomTypeId, LocalDate night) {
        return jdbc.queryForObject("select available from inventory where room_type_id = ? and stay_date = ?",
                Integer.class, roomTypeId, night);
    }

    protected int bookingCount(long roomTypeId) {
        return jdbc.queryForObject("select count(*) from booking where room_type_id = ?", Integer.class, roomTypeId);
    }
}
