package com.ticketbooking.booking;

import com.ticketbooking.booking.catalog.CatalogProperties;
import com.ticketbooking.booking.hold.HoldProperties;
import com.ticketbooking.booking.security.JwtProperties;
import java.util.TimeZone;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties({JwtProperties.class, CatalogProperties.class, HoldProperties.class})
public class BookingServiceApplication {

    static {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
    }

    public static void main(String[] args) {
        SpringApplication.run(BookingServiceApplication.class, args);
    }
}
