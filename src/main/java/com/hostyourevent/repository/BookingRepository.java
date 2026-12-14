package com.hostyourevent.repository;

import com.hostyourevent.entity.Booking;
import com.hostyourevent.entity.BookingStatus;
import java.time.Instant;
import java.util.Collection;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BookingRepository extends JpaRepository<Booking, Long> {

    @Query("""
            SELECT DISTINCT b FROM Booking b
            JOIN FETCH b.venue v
            JOIN FETCH v.owner
            JOIN FETCH b.booker
            LEFT JOIN FETCH b.halls
            LEFT JOIN FETCH b.payment
            WHERE b.id = :id
            """)
    Optional<Booking> findDetailedById(@Param("id") Long id);

    @Query(
            value = """
                    SELECT b FROM Booking b
                    WHERE b.booker.id = :bookerId
                    """,
            countQuery = """
                    SELECT COUNT(b) FROM Booking b
                    WHERE b.booker.id = :bookerId
                    """)
    Page<Booking> findByBookerId(@Param("bookerId") Long bookerId, Pageable pageable);

    @Query("""
            SELECT CASE WHEN COUNT(b) > 0 THEN true ELSE false END
            FROM Booking b
            JOIN b.halls h
            WHERE h.id IN :hallIds
              AND b.status IN :statuses
              AND b.startDateTime < :end
              AND b.endDateTime > :start
              AND (:excludeBookingId IS NULL OR b.id <> :excludeBookingId)
            """)
    boolean existsOverlapping(
            @Param("hallIds") Collection<Long> hallIds,
            @Param("start") Instant start,
            @Param("end") Instant end,
            @Param("statuses") Collection<BookingStatus> statuses,
            @Param("excludeBookingId") Long excludeBookingId);

    @Query(
            value = """
                    SELECT DISTINCT b FROM Booking b
                    JOIN b.venue v
                    JOIN b.booker booker
                    LEFT JOIN b.halls h
                    WHERE (:ownerId IS NULL OR v.owner.id = :ownerId)
                      AND (:venueId IS NULL OR v.id = :venueId)
                      AND (:bookingId IS NULL OR b.id = :bookingId)
                      AND (:status IS NULL OR b.status = :status)
                      AND (:hallId IS NULL OR h.id = :hallId)
                      AND (
                            :name IS NULL
                            OR LOWER(v.name) LIKE LOWER(CONCAT('%', :name, '%'))
                            OR LOWER(COALESCE(booker.fullName, '')) LIKE LOWER(CONCAT('%', :name, '%'))
                      )
                    """,
            countQuery = """
                    SELECT COUNT(DISTINCT b) FROM Booking b
                    JOIN b.venue v
                    JOIN b.booker booker
                    LEFT JOIN b.halls h
                    WHERE (:ownerId IS NULL OR v.owner.id = :ownerId)
                      AND (:venueId IS NULL OR v.id = :venueId)
                      AND (:bookingId IS NULL OR b.id = :bookingId)
                      AND (:status IS NULL OR b.status = :status)
                      AND (:hallId IS NULL OR h.id = :hallId)
                      AND (
                            :name IS NULL
                            OR LOWER(v.name) LIKE LOWER(CONCAT('%', :name, '%'))
                            OR LOWER(COALESCE(booker.fullName, '')) LIKE LOWER(CONCAT('%', :name, '%'))
                      )
                    """)
    Page<Booking> findManaged(
            @Param("ownerId") Long ownerId,
            @Param("venueId") Long venueId,
            @Param("bookingId") Long bookingId,
            @Param("hallId") Long hallId,
            @Param("name") String name,
            @Param("status") BookingStatus status,
            Pageable pageable);
}
