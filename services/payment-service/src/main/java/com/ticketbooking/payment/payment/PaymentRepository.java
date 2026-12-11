package com.ticketbooking.payment.payment;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentRepository extends JpaRepository<Payment, UUID> {

    Optional<Payment> findByBookingId(UUID bookingId);

    Optional<Payment> findByGatewayOrderId(String gatewayOrderId);

    List<Payment> findByBookingNotifiedFalseAndStatusIn(Collection<PaymentStatus> statuses);
}
