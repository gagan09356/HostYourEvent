package com.hostyourevent.repository;

import com.hostyourevent.entity.Hall;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface HallRepository extends JpaRepository<Hall, Long> {

    List<Hall> findByIdInAndVenueId(Collection<Long> ids, Long venueId);

    @Query("""
            SELECT h FROM Hall h
            JOIN FETCH h.venue v
            LEFT JOIN FETCH h.pricing
            WHERE h.id = :hallId AND v.id = :venueId
            """)
    Optional<Hall> findByIdAndVenueIdWithPricing(
            @Param("hallId") Long hallId, @Param("venueId") Long venueId);
}
