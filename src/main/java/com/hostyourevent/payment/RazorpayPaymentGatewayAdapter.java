package com.hostyourevent.payment;

import com.hostyourevent.config.RazorpayProperties;
import com.hostyourevent.exceptions.ApiException;
import com.razorpay.Order;
import com.razorpay.RazorpayClient;
import com.razorpay.RazorpayException;
import com.razorpay.Utils;
import java.util.Optional;
import org.json.JSONObject;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

@Service
public class RazorpayPaymentGatewayAdapter implements PaymentGateway {

    private final RazorpayProperties properties;

    public RazorpayPaymentGatewayAdapter(RazorpayProperties properties) {
        this.properties = properties;
    }

    @Override
    public PaymentProvider getProvider() {
        return PaymentProvider.RAZORPAY;
    }

    @Override
    public String getPublicClientKey() {
        return properties.getKeyId();
    }

    @Override
    public CreateOrderResult createOrder(CreateOrderRequest request) {
        try {
            RazorpayClient client = new RazorpayClient(properties.getKeyId(), properties.getKeySecret());
            JSONObject body = new JSONObject();
            body.put("amount", request.amountMinor());
            body.put("currency", request.currency());
            body.put("receipt", request.receipt());
            body.put("payment_capture", 1);
            Order order = client.orders.create(body);
            String orderId = order.get("id");
            return new CreateOrderResult(orderId, request.amountMinor(), request.currency());
        } catch (RazorpayException ex) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "Unable to create payment order");
        }
    }

    @Override
    public boolean verifyPaymentSignature(VerifyPaymentSignatureRequest request) {
        try {
            JSONObject options = new JSONObject();
            options.put("razorpay_order_id", request.orderId());
            options.put("razorpay_payment_id", request.paymentId());
            options.put("razorpay_signature", request.signature());
            return Utils.verifyPaymentSignature(options, properties.getKeySecret());
        } catch (RazorpayException ex) {
            return false;
        }
    }

    @Override
    public boolean verifyWebhookSignature(String payload, String signatureHeader) {
        try {
            return Utils.verifyWebhookSignature(payload, signatureHeader, properties.getWebhookSecret());
        } catch (RazorpayException ex) {
            return false;
        }
    }

    @Override
    public Optional<WebhookPaymentEvent> parseWebhookPayload(String payload) {
        JSONObject body = new JSONObject(payload);
        String event = body.optString("event", "");
        if (!"payment.captured".equals(event) && !"order.paid".equals(event)) {
            return Optional.empty();
        }

        JSONObject payloadNode = body.optJSONObject("payload");
        if (payloadNode == null) {
            return Optional.empty();
        }

        String orderId = extractOrderId(payloadNode);
        if (!StringUtils.hasText(orderId)) {
            return Optional.empty();
        }

        return Optional.of(new WebhookPaymentEvent(orderId, extractPaymentId(payloadNode), event));
    }

    private String extractOrderId(JSONObject payloadNode) {
        JSONObject paymentEntity = entity(payloadNode, "payment");
        if (paymentEntity != null && paymentEntity.has("order_id")) {
            return paymentEntity.optString("order_id", null);
        }
        JSONObject orderEntity = entity(payloadNode, "order");
        if (orderEntity != null && orderEntity.has("id")) {
            return orderEntity.optString("id", null);
        }
        return null;
    }

    private String extractPaymentId(JSONObject payloadNode) {
        JSONObject paymentEntity = entity(payloadNode, "payment");
        if (paymentEntity != null && paymentEntity.has("id")) {
            return paymentEntity.optString("id", null);
        }
        return null;
    }

    private JSONObject entity(JSONObject payloadNode, String key) {
        JSONObject wrapper = payloadNode.optJSONObject(key);
        if (wrapper == null) {
            return null;
        }
        Object entity = wrapper.opt("entity");
        if (entity instanceof JSONObject jsonObject) {
            return jsonObject;
        }
        return null;
    }
}
