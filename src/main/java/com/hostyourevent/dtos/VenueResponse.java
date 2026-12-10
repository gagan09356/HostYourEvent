package com.hostyourevent.dtos;

import com.hostyourevent.entity.VenueStatus;
import java.time.Instant;
import java.util.List;

public class VenueResponse {

    private final Long id;
    private final String name;
    private final AddressResponse address;
    private final Long ownerId;
    private final VenueStatus status;
    private final List<HallResponse> halls;
    private final Instant createdAt;

    public VenueResponse(
            Long id,
            String name,
            AddressResponse address,
            Long ownerId,
            VenueStatus status,
            List<HallResponse> halls,
            Instant createdAt) {
        this.id = id;
        this.name = name;
        this.address = address;
        this.ownerId = ownerId;
        this.status = status;
        this.halls = halls;
        this.createdAt = createdAt;
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public AddressResponse getAddress() {
        return address;
    }

    public Long getOwnerId() {
        return ownerId;
    }

    public VenueStatus getStatus() {
        return status;
    }

    public List<HallResponse> getHalls() {
        return halls;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
