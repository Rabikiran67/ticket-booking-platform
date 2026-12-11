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

    public RealtimeRedisConfig(StringRedisTemplate redis) {
        try {
            redis.execute(connection -> {
                connection.serverCommands().setConfig("notify-keyspace-events", "Ex");
                return null;
            }, true);
        } catch (RuntimeException ignored) {
            // The compose file also starts Redis with this flag. A locked-down server can refuse CONFIG.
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
