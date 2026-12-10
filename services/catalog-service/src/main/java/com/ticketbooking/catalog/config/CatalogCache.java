package com.ticketbooking.catalog.config;

import java.util.Collection;
import java.util.UUID;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.stereotype.Component;

@Component
public class CatalogCache {

    private final CacheManager cacheManager;

    public CatalogCache(CacheManager cacheManager) {
        this.cacheManager = cacheManager;
    }

    public void evictShow(UUID showId) {
        evict("show", showId);
        evict("showSeats", showId);
    }

    public void evictShows(Collection<UUID> showIds) {
        showIds.forEach(this::evictShow);
    }

    private void evict(String cacheName, Object key) {
        Cache cache = cacheManager.getCache(cacheName);
        if (cache != null) {
            cache.evict(key);
        }
    }
}
