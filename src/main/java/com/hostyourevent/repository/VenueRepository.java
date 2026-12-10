package com.hostyourevent.repository;

import com.hostyourevent.entity.Venue;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface VenueRepository extends JpaRepository<Venue, Long> {

    Optional<Venue> findByIdAndOwnerId(Long id, Long ownerId);

    @Query("""
            SELECT v FROM Venue v
            WHERE (:ownerId IS NULL OR v.owner.id = :ownerId)
              AND (:name IS NULL OR LOWER(v.name) LIKE LOWER(CONCAT('%', :name, '%')))
              AND (:city IS NULL OR LOWER(v.address.city) LIKE LOWER(CONCAT('%', :city, '%')))
            """)
    Page<Venue> findFiltered(
            @Param("ownerId") Long ownerId,
            @Param("name") String name,
            @Param("city") String city,
            Pageable pageable);
}
