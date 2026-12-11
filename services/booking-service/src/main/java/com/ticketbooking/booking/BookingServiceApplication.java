package com.ticketbooking.booking;

import com.ticketbooking.booking.catalog.CatalogProperties;
import com.ticketbooking.booking.hold.HoldProperties;
import com.ticketbooking.booking.payment.PaymentProperties;
import com.ticketbooking.booking.security.InternalApiProperties;
import com.ticketbooking.booking.security.JwtProperties;
import com.ticketbooking.booking.realtime.RealtimeProperties;
import com.ticketbooking.booking.ticket.TicketProperties;
import java.util.TimeZone;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
@EnableConfigurationProperties({
        JwtProperties.class,
        CatalogProperties.class,
        HoldProperties.class,
        PaymentProperties.class,
        InternalApiProperties.class,
        TicketProperties.class,
        RealtimeProperties.class
})
public class BookingServiceApplication {

    static {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
    }

    public static void main(String[] args) {
        SpringApplication.run(BookingServiceApplication.class, args);
    }
}
