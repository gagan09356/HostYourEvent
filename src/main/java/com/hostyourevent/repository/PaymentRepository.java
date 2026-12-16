package com.hostyourevent.repository;

import com.hostyourevent.entity.Payment;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

    Optional<Payment> findByBookingId(Long bookingId);

    Optional<Payment> findByProviderOrderId(String providerOrderId);

    @Query("""
            SELECT p FROM Payment p
            JOIN FETCH p.booking b
            JOIN FETCH b.venue
            JOIN FETCH b.booker
            WHERE p.providerOrderId = :orderId
            """)
    Optional<Payment> findDetailedByProviderOrderId(@Param("orderId") String orderId);
}
