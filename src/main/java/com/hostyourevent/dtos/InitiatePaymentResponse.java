package com.hostyourevent.dtos;

import com.hostyourevent.payment.PaymentProvider;
import java.math.BigDecimal;

public class InitiatePaymentResponse {

    private final PaymentProvider provider;
    private final String keyId;
    private final String orderId;
    private final BigDecimal amount;
    private final long amountPaise;
    private final String currency;
    private final Long bookingId;

    public InitiatePaymentResponse(
            PaymentProvider provider,
            String keyId,
            String orderId,
            BigDecimal amount,
            long amountPaise,
            String currency,
            Long bookingId) {
        this.provider = provider;
        this.keyId = keyId;
        this.orderId = orderId;
        this.amount = amount;
        this.amountPaise = amountPaise;
        this.currency = currency;
        this.bookingId = bookingId;
    }

    public PaymentProvider getProvider() {
        return provider;
    }

    public String getKeyId() {
        return keyId;
    }

    public String getOrderId() {
        return orderId;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public long getAmountPaise() {
        return amountPaise;
    }

    public String getCurrency() {
        return currency;
    }

    public Long getBookingId() {
        return bookingId;
    }
}
