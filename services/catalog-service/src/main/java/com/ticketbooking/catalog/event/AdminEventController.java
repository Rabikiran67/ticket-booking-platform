package com.ticketbooking.catalog.event;

import com.ticketbooking.catalog.event.EventResponses.EventDetails;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/events")
@PreAuthorize("hasRole('ADMIN')")
public class AdminEventController {

    private final EventAdminService eventAdminService;

    public AdminEventController(EventAdminService eventAdminService) {
        this.eventAdminService = eventAdminService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public EventDetails create(@Valid @RequestBody EventWriteRequest request) {
        return eventAdminService.create(request);
    }

    @PutMapping("/{id}")
    public EventDetails update(@PathVariable UUID id, @Valid @RequestBody EventWriteRequest request) {
        return eventAdminService.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID id) {
        eventAdminService.delete(id);
    }
}
