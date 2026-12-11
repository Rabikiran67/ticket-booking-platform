package com.ticketbooking.payment;

import com.ticketbooking.payment.config.MockGatewayProperties;
import com.ticketbooking.payment.security.InternalApiProperties;
import com.ticketbooking.payment.security.JwtProperties;
import com.ticketbooking.payment.security.WebhookProperties;
import java.util.TimeZone;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
@EnableConfigurationProperties({
        JwtProperties.class,
        WebhookProperties.class,
        InternalApiProperties.class,
        MockGatewayProperties.class
})
public class PaymentServiceApplication {

    static {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
    }

    public static void main(String[] args) {
        SpringApplication.run(PaymentServiceApplication.class, args);
    }
}
