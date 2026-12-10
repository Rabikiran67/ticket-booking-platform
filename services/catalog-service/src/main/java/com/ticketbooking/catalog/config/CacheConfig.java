package com.ticketbooking.catalog.config;

import java.time.Duration;
import java.util.Map;
import org.springframework.cache.annotation.CachingConfigurer;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.interceptor.CacheErrorHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.serializer.GenericJacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext.SerializationPair;
import tools.jackson.databind.DefaultTyping;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.jsontype.BasicPolymorphicTypeValidator;
import tools.jackson.databind.jsontype.PolymorphicTypeValidator;

@Configuration
@EnableCaching
public class CacheConfig implements CachingConfigurer {

    @Bean
    RedisCacheManager cacheManager(RedisConnectionFactory connectionFactory) {
        // Built-in typing is NON_FINAL, and records are final, so a hit came back as a Map.
        // enableDefaultTyping turns the serializer's type-hint reader on. NON_FINAL_AND_RECORDS
        // includes those records. The hint property is @class.
        PolymorphicTypeValidator types = BasicPolymorphicTypeValidator.builder()
                .allowIfSubType("com.ticketbooking.catalog")
                .allowIfSubType("java.")
                .build();
        GenericJacksonJsonRedisSerializer json = GenericJacksonJsonRedisSerializer.builder()
                .enableDefaultTyping(types)
                .customize(builder -> builder
                        .activateDefaultTypingAsProperty(types, DefaultTyping.NON_FINAL_AND_RECORDS, "@class")
                        .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false))
                .build();
        RedisCacheConfiguration base = RedisCacheConfiguration.defaultCacheConfig()
                .prefixCacheNameWith("catalog::")
                .serializeValuesWith(SerializationPair.fromSerializer(json))
                .disableCachingNullValues();
        Map<String, RedisCacheConfiguration> caches = Map.of(
                "event", base.entryTtl(Duration.ofMinutes(10)),
                "show", base.entryTtl(Duration.ofMinutes(10)),
                "showSeats", base.entryTtl(Duration.ofHours(1)),
                "cities", base.entryTtl(Duration.ofHours(1)));
        return RedisCacheManager.builder(connectionFactory)
                .cacheDefaults(base.entryTtl(Duration.ofMinutes(10)))
                .withInitialCacheConfigurations(caches)
                .build();
    }

    @Override
    public CacheErrorHandler errorHandler() {
        return new FailOpenCacheErrorHandler();
    }
}
