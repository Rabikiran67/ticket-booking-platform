package com.ticketbooking.user;

import static org.assertj.core.api.Assertions.assertThat;

import com.ticketbooking.user.user.User;
import com.ticketbooking.user.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@Testcontainers
@ActiveProfiles("test")
class UserServiceApplicationIT {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17");

    @Autowired
    private UserRepository userRepository;

    @Test
    void savesAndFindsUserByEmail() {
        userRepository.save(new User("ada@example.com", "not-a-real-hash", "Ada Lovelace"));

        User found = userRepository.findByEmail("ada@example.com").orElseThrow();

        assertThat(found.getId()).isNotNull();
        assertThat(found.getFullName()).isEqualTo("Ada Lovelace");
        assertThat(found.getPasswordHash()).isEqualTo("not-a-real-hash");
        assertThat(found.getRole()).isEqualTo("USER");
        assertThat(found.getCreatedAt()).isNotNull();
        assertThat(found.getUpdatedAt()).isNotNull();
    }
}
