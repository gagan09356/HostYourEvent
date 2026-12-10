package com.hostyourevent.dtos;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

public class CreateVenueRequest {

    @NotBlank
    @Size(max = 255)
    private String name;

    @NotNull
    @Valid
    private AddressRequest address;

    @Valid
    private List<HallRequest> halls;

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public AddressRequest getAddress() {
        return address;
    }

    public void setAddress(AddressRequest address) {
        this.address = address;
    }

    public List<HallRequest> getHalls() {
        return halls;
    }

    public void setHalls(List<HallRequest> halls) {
        this.halls = halls;
    }
}
