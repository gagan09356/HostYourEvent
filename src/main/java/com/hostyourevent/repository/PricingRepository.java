package com.hostyourevent.repository;

import com.hostyourevent.entity.Pricing;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PricingRepository extends JpaRepository<Pricing, Long> {

    Optional<Pricing> findByHallId(Long hallId);
}
