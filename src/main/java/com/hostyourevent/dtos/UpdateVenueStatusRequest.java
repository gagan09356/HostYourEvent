package com.hostyourevent.dtos;

import com.hostyourevent.entity.VenueStatus;
import jakarta.validation.constraints.NotNull;

public class UpdateVenueStatusRequest {

    @NotNull
    private VenueStatus status;

    public VenueStatus getStatus() {
        return status;
    }

    public void setStatus(VenueStatus status) {
        this.status = status;
    }
}
