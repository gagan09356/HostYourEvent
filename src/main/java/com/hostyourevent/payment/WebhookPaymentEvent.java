package com.hostyourevent.payment;

public record WebhookPaymentEvent(String orderId, String paymentId, String eventType) {
}
