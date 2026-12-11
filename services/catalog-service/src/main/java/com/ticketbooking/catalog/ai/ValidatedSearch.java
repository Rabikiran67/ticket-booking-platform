package com.ticketbooking.catalog.ai;

import com.ticketbooking.catalog.event.EventSearch;
import java.util.List;

public record ValidatedSearch(SearchIntent intent, EventSearch filters, List<String> warnings) {}
