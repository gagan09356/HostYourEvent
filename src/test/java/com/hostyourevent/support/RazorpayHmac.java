package com.hostyourevent.support;

import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

public final class RazorpayHmac {

    private RazorpayHmac() {
    }

    public static String paymentSignature(String orderId, String paymentId, String keySecret) {
        return hmacSha256Hex(orderId + "|" + paymentId, keySecret);
    }

    public static String webhookSignature(String payload, String webhookSecret) {
        return hmacSha256Hex(payload, webhookSecret);
    }

    private static String hmacSha256Hex(String data, String secret) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException("Unable to compute HMAC", ex);
        }
    }
}
