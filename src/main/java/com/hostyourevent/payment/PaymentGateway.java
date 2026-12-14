package com.hostyourevent.payment;

import java.util.Optional;

public interface PaymentGateway {

    PaymentProvider getProvider();

    String getPublicClientKey();

    CreateOrderResult createOrder(CreateOrderRequest request);

    boolean verifyPaymentSignature(VerifyPaymentSignatureRequest request);

    boolean verifyWebhookSignature(String payload, String signatureHeader);

    Optional<WebhookPaymentEvent> parseWebhookPayload(String payload);
}
