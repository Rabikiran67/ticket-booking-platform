package com.ticketbooking.booking.hold;

import com.ticketbooking.booking.security.CurrentUser;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class HoldController {

    private final HoldService holdService;

    public HoldController(HoldService holdService) {
        this.holdService = holdService;
    }

    @PostMapping("/shows/{showId}/holds")
    @ResponseStatus(HttpStatus.CREATED)
    public HoldResponse create(
            @PathVariable UUID showId,
            @Valid @RequestBody HoldRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        return holdService.create(CurrentUser.id(jwt), showId, request.seatIds());
    }

    @GetMapping("/holds/{holdId}")
    public HoldResponse get(@PathVariable UUID holdId, @AuthenticationPrincipal Jwt jwt) {
        return holdService.get(CurrentUser.id(jwt), holdId);
    }

    @DeleteMapping("/holds/{holdId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void release(@PathVariable UUID holdId, @AuthenticationPrincipal Jwt jwt) {
        holdService.release(CurrentUser.id(jwt), holdId);
    }
}
