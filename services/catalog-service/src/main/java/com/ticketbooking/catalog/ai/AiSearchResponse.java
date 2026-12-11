package com.ticketbooking.catalog.ai;

import com.ticketbooking.catalog.common.PageResponse;
import com.ticketbooking.catalog.event.EventResponses.EventSummary;
import java.util.List;

public record AiSearchResponse(
        SearchIntent intent,
        AppliedFilters appliedFilters,
        List<String> warnings,
        PageResponse<EventSummary> results,
        String source) {

    public AiSearchResponse {
        warnings = warnings == null ? List.of() : List.copyOf(warnings);
    }
}
