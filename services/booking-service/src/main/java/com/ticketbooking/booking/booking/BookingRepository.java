package com.ticketbooking.booking.booking;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BookingRepository extends JpaRepository<Booking, UUID> {

    @EntityGraph(attributePaths = "seats")
    Optional<Booking> findWithSeatsByUserIdAndIdempotencyKey(UUID userId, UUID idempotencyKey);

    @EntityGraph(attributePaths = "seats")
    Optional<Booking> findWithSeatsById(UUID id);

    @EntityGraph(attributePaths = "seats")
    Page<Booking> findByUserId(UUID userId, Pageable pageable);
}
