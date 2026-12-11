package com.ticketbooking.booking.realtime;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.PatternTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;

@Configuration
public class RealtimeRedisConfig {

    public RealtimeRedisConfig(StringRedisTemplate redis, RealtimeProperties properties) {
        if (!properties.configureKeyspaceEvents()) {
            return;
        }
        try {
            redis.execute(connection -> {
                connection.serverCommands().setConfig("notify-keyspace-events", "Ex");
                return null;
            }, true);
        } catch (RuntimeException ignored) {
            // Local Redis can refuse CONFIG if it was started read-only. The compose file also sets the flag.
        }
    }

    @Bean
    RedisMessageListenerContainer seatUpdateListener(
            RedisConnectionFactory connectionFactory,
            SeatUpdateSubscriber subscriber,
            HoldExpiryListener holdExpiryListener) {
        RedisMessageListenerContainer container = new RedisMessageListenerContainer();
        container.setConnectionFactory(connectionFactory);
        container.addMessageListener(subscriber, new ChannelTopic(SeatUpdateFanout.CHANNEL));
        container.addMessageListener(holdExpiryListener, new PatternTopic("__keyevent@*__:expired"));
        return container;
    }
}
