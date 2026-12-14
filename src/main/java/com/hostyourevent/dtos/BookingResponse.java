package com.hostyourevent.dtos;

import com.hostyourevent.entity.BookingStatus;
import java.time.Instant;
import java.util.List;

public class BookingResponse {

    private final Long id;
    private final Long venueId;
    private final String venueName;
    private final Long bookerId;
    private final String bookerFullName;
    private final List<Long> hallIds;
    private final Instant startDateTime;
    private final Instant endDateTime;
    private final int guestCount;
    private final String notes;
    private final BookingStatus status;
    private final Instant createdAt;
    private final PaymentResponse payment;

    public BookingResponse(
            Long id,
            Long venueId,
            String venueName,
            Long bookerId,
            String bookerFullName,
            List<Long> hallIds,
            Instant startDateTime,
            Instant endDateTime,
            int guestCount,
            String notes,
            BookingStatus status,
            Instant createdAt,
            PaymentResponse payment) {
        this.id = id;
        this.venueId = venueId;
        this.venueName = venueName;
        this.bookerId = bookerId;
        this.bookerFullName = bookerFullName;
        this.hallIds = hallIds;
        this.startDateTime = startDateTime;
        this.endDateTime = endDateTime;
        this.guestCount = guestCount;
        this.notes = notes;
        this.status = status;
        this.createdAt = createdAt;
        this.payment = payment;
    }

    public Long getId() {
        return id;
    }

    public Long getVenueId() {
        return venueId;
    }

    public String getVenueName() {
        return venueName;
    }

    public Long getBookerId() {
        return bookerId;
    }

    public String getBookerFullName() {
        return bookerFullName;
    }

    public List<Long> getHallIds() {
        return hallIds;
    }

    public Instant getStartDateTime() {
        return startDateTime;
    }

    public Instant getEndDateTime() {
        return endDateTime;
    }

    public int getGuestCount() {
        return guestCount;
    }

    public String getNotes() {
        return notes;
    }

    public BookingStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public PaymentResponse getPayment() {
        return payment;
    }
}
