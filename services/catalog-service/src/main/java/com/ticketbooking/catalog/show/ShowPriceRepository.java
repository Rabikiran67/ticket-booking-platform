package com.ticketbooking.catalog.show;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ShowPriceRepository extends JpaRepository<ShowPrice, ShowPriceId> {
}
