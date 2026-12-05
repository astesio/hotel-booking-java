package dev.astesio.hotelbooking.inventory;

/**
 * Projection filled straight from JPQL ("select new ..."): no entity is loaded, no N+1.
 *
 * @param available the lowest availability across the requested nights
 * @param nightsWithInventory how many of the requested nights have an inventory row
 */
public record RoomAvailability(
        Long roomTypeId,
        String name,
        int capacity,
        int available,
        long nightsWithInventory) {
}
