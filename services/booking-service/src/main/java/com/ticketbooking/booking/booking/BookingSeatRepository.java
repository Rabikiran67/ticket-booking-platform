package com.ticketbooking.booking.booking;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BookingSeatRepository extends JpaRepository<BookingSeat, BookingSeatId> {

    @Query("""
            select s.id.seatId from BookingSeat s
            where s.showId = :showId and s.releasedAt is null and s.id.seatId in :seatIds
            """)
    List<UUID> findActiveSeatIds(@Param("showId") UUID showId, @Param("seatIds") Collection<UUID> seatIds);

    @Query("""
            select s.id.seatId from BookingSeat s
            where s.showId = :showId and s.releasedAt is null
            """)
    List<UUID> findActiveSeatIds(@Param("showId") UUID showId);

    @Query("""
            select new com.ticketbooking.booking.booking.ActiveSeat(s.id.seatId, b.status)
            from BookingSeat s join s.booking b
            where s.showId = :showId and s.releasedAt is null
            """)
    List<ActiveSeat> findActiveSeats(@Param("showId") UUID showId);
}
