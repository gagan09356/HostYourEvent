package com.hostyourevent.dtos;

import java.math.BigDecimal;

public class PricingResponse {

    private final Long id;
    private final BigDecimal amount;
    private final String currency;

    public PricingResponse(Long id, BigDecimal amount, String currency) {
        this.id = id;
        this.amount = amount;
        this.currency = currency;
    }

    public Long getId() {
        return id;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getCurrency() {
        return currency;
    }
}
