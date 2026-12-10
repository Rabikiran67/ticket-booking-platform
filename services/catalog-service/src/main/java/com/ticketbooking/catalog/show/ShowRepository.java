package com.ticketbooking.catalog.show;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ShowRepository extends JpaRepository<Show, UUID> {

    @Query("""
            select distinct s from Show s
            join fetch s.screen sc
            join fetch sc.venue v
            where s.event.id = :eventId
              and s.status = com.ticketbooking.catalog.show.ShowStatus.SCHEDULED
              and s.startTime >= :from
              and s.startTime < :to
              and (:city = '' or lower(v.city) = lower(:city))
            order by s.startTime
            """)
    List<Show> findUpcoming(
            @Param("eventId") UUID eventId,
            @Param("from") OffsetDateTime from,
            @Param("to") OffsetDateTime to,
            @Param("city") String city);

    @Query("""
            select s from Show s
            join fetch s.event
            join fetch s.screen sc
            join fetch sc.venue
            left join fetch s.prices
            where s.id = :id
            """)
    Optional<Show> findDetailedById(@Param("id") UUID id);

    @Query("""
            select count(s) from Show s
            where s.screen.id = :screenId
              and s.status = com.ticketbooking.catalog.show.ShowStatus.SCHEDULED
              and s.startTime < :endTime
              and s.endTime > :startTime
            """)
    long countOverlapping(
            @Param("screenId") UUID screenId,
            @Param("startTime") OffsetDateTime startTime,
            @Param("endTime") OffsetDateTime endTime);

    @Query("select s.id from Show s where s.event.id = :eventId")
    List<UUID> findIdsByEventId(@Param("eventId") UUID eventId);

    boolean existsByEventId(UUID eventId);
}
