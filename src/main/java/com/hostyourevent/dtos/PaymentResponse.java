package com.hostyourevent.dtos;

import com.hostyourevent.entity.PaymentStatus;
import com.hostyourevent.payment.PaymentProvider;
import java.math.BigDecimal;

public class PaymentResponse {

    private final Long id;
    private final BigDecimal amount;
    private final String currency;
    private final PaymentProvider provider;
    private final String orderId;
    private final String paymentId;
    private final PaymentStatus status;

    public PaymentResponse(
            Long id,
            BigDecimal amount,
            String currency,
            PaymentProvider provider,
            String orderId,
            String paymentId,
            PaymentStatus status) {
        this.id = id;
        this.amount = amount;
        this.currency = currency;
        this.provider = provider;
        this.orderId = orderId;
        this.paymentId = paymentId;
        this.status = status;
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

    public PaymentProvider getProvider() {
        return provider;
    }

    public String getOrderId() {
        return orderId;
    }

    public String getPaymentId() {
        return paymentId;
    }

    public PaymentStatus getStatus() {
        return status;
    }
}
