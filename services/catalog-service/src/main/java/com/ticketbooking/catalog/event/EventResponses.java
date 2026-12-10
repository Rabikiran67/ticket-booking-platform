package com.ticketbooking.catalog.event;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

public final class EventResponses {

    private EventResponses() {
    }

    public record EventSummary(
            UUID id,
            String title,
            String category,
            String language,
            int durationMinutes,
            String posterUrl) {

        public static EventSummary from(Event event) {
            return new EventSummary(
                    event.getId(),
                    event.getTitle(),
                    event.getCategory().name(),
                    event.getLanguage(),
                    event.getDurationMinutes(),
                    event.getPosterUrl());
        }
    }

    public record EventDetails(
            UUID id,
            String title,
            String description,
            String category,
            String language,
            int durationMinutes,
            String ageRating,
            LocalDate releaseDate,
            String posterUrl,
            OffsetDateTime createdAt,
            OffsetDateTime updatedAt) {

        public static EventDetails from(Event event) {
            return new EventDetails(
                    event.getId(),
                    event.getTitle(),
                    event.getDescription(),
                    event.getCategory().name(),
                    event.getLanguage(),
                    event.getDurationMinutes(),
                    event.getAgeRating(),
                    event.getReleaseDate(),
                    event.getPosterUrl(),
                    event.getCreatedAt(),
                    event.getUpdatedAt());
        }
    }
}
