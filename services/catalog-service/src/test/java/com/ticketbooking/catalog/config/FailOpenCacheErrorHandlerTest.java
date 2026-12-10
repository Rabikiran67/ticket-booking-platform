package com.ticketbooking.catalog.config;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.springframework.cache.Cache;

class FailOpenCacheErrorHandlerTest {

    @Test
    void cacheErrorsAreSwallowed() {
        Cache cache = mock(Cache.class);
        when(cache.getName()).thenReturn("event");
        FailOpenCacheErrorHandler handler = new FailOpenCacheErrorHandler();
        RuntimeException failure = new RuntimeException("redis down");
        handler.handleCacheGetError(failure, cache, "event");
        handler.handleCachePutError(failure, cache, "event", "value");
        handler.handleCacheEvictError(failure, cache, "event");
        handler.handleCacheClearError(failure, cache);
    }
}
