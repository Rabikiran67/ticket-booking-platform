package com.ticketbooking.catalog.show;

import com.ticketbooking.catalog.show.ShowResponses.SeatLayout;
import com.ticketbooking.catalog.show.ShowResponses.ShowDetails;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/shows")
public class ShowController {

    private final ShowQueryService showQueryService;

    public ShowController(ShowQueryService showQueryService) {
        this.showQueryService = showQueryService;
    }

    @GetMapping("/{id}")
    public ShowDetails get(@PathVariable UUID id) {
        return showQueryService.get(id);
    }

    @GetMapping("/{id}/seats")
    public SeatLayout seats(@PathVariable UUID id) {
        return showQueryService.seats(id);
    }
}
