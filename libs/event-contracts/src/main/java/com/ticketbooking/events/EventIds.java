package com.ticketbooking.events;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

final class EventIds {

    static final int VERSION = 1;

    private EventIds() {
    }

    static UUID id() {
        return UUID.randomUUID();
    }

    static OffsetDateTime now() {
        return OffsetDateTime.now(ZoneOffset.UTC);
    }
}
