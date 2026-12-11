package com.hostyourevent.dtos;

import java.util.List;

public class HallResponse {

    private final Long id;
    private final String name;
    private final int capacity;
    private final List<String> activities;
    private final List<String> offerings;
    private final PricingResponse pricing;

    public HallResponse(
            Long id,
            String name,
            int capacity,
            List<String> activities,
            List<String> offerings,
            PricingResponse pricing) {
        this.id = id;
        this.name = name;
        this.capacity = capacity;
        this.activities = activities;
        this.offerings = offerings;
        this.pricing = pricing;
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public int getCapacity() {
        return capacity;
    }

    public List<String> getActivities() {
        return activities;
    }

    public List<String> getOfferings() {
        return offerings;
    }

    public PricingResponse getPricing() {
        return pricing;
    }
}
