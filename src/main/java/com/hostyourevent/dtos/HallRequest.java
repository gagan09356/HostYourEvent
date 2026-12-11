package com.hostyourevent.dtos;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

public class HallRequest {

    @NotBlank
    @Size(max = 255)
    private String name;

    @NotNull
    @Min(1)
    private Integer capacity;

    private List<@NotBlank @Size(max = 255) String> activities;

    private List<@NotBlank @Size(max = 255) String> offerings;

    @NotNull
    @Valid
    private PricingRequest pricing;

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public Integer getCapacity() {
        return capacity;
    }

    public void setCapacity(Integer capacity) {
        this.capacity = capacity;
    }

    public List<String> getActivities() {
        return activities;
    }

    public void setActivities(List<String> activities) {
        this.activities = activities;
    }

    public List<String> getOfferings() {
        return offerings;
    }

    public void setOfferings(List<String> offerings) {
        this.offerings = offerings;
    }

    public PricingRequest getPricing() {
        return pricing;
    }

    public void setPricing(PricingRequest pricing) {
        this.pricing = pricing;
    }
}
