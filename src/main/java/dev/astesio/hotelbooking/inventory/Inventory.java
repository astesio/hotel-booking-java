package dev.astesio.hotelbooking.inventory;

import dev.astesio.hotelbooking.hotel.RoomType;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import java.time.LocalDate;

/** Rooms of one type available on one night. */
@Entity
public class Inventory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "room_type_id")
    private RoomType roomType;

    private LocalDate stayDate;

    private int total;

    private int available;

    protected Inventory() {
        // required by JPA
    }

    public Long getId() {
        return id;
    }

    public RoomType getRoomType() {
        return roomType;
    }

    public LocalDate getStayDate() {
        return stayDate;
    }

    public int getTotal() {
        return total;
    }

    public int getAvailable() {
        return available;
    }
}
