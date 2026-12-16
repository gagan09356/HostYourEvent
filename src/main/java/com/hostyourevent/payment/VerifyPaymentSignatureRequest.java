package com.hostyourevent.payment;

public record VerifyPaymentSignatureRequest(String orderId, String paymentId, String signature) {
}
