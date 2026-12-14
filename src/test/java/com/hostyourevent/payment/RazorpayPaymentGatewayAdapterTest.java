package com.hostyourevent.payment;

import static org.assertj.core.api.Assertions.assertThat;

import com.hostyourevent.config.RazorpayProperties;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class RazorpayPaymentGatewayAdapterTest {

    private RazorpayPaymentGatewayAdapter adapter;

    @BeforeEach
    void setUp() {
        RazorpayProperties properties = new RazorpayProperties();
        properties.setKeyId("rzp_test_key");
        properties.setKeySecret("test_secret");
        properties.setWebhookSecret("whsec_test");
        adapter = new RazorpayPaymentGatewayAdapter(properties);
    }

    @Test
    void getProvider_returnsRazorpay() {
        assertThat(adapter.getProvider()).isEqualTo(PaymentProvider.RAZORPAY);
    }

    @Test
    void parseWebhookPayload_paymentCaptured_extractsOrderAndPaymentIds() {
        String payload = """
                {
                  "event":"payment.captured",
                  "payload":{
                    "payment":{
                      "entity":{
                        "id":"pay_cap_1",
                        "order_id":"order_cap_1"
                      }
                    }
                  }
                }
                """;

        Optional<WebhookPaymentEvent> result = adapter.parseWebhookPayload(payload);

        assertThat(result).isPresent();
        assertThat(result.get().orderId()).isEqualTo("order_cap_1");
        assertThat(result.get().paymentId()).isEqualTo("pay_cap_1");
        assertThat(result.get().eventType()).isEqualTo("payment.captured");
    }

    @Test
    void parseWebhookPayload_orderPaid_withPaymentEntity_extractsIds() {
        String payload = """
                {
                  "event":"order.paid",
                  "payload":{
                    "payment":{
                      "entity":{
                        "id":"pay_order_1",
                        "order_id":"order_paid_1"
                      }
                    }
                  }
                }
                """;

        Optional<WebhookPaymentEvent> result = adapter.parseWebhookPayload(payload);

        assertThat(result).isPresent();
        assertThat(result.get().orderId()).isEqualTo("order_paid_1");
        assertThat(result.get().paymentId()).isEqualTo("pay_order_1");
        assertThat(result.get().eventType()).isEqualTo("order.paid");
    }

    @Test
    void parseWebhookPayload_orderPaid_orderEntityOnly_extractsOrderId() {
        String payload = """
                {
                  "event":"order.paid",
                  "payload":{
                    "order":{
                      "entity":{
                        "id":"order_only_1"
                      }
                    }
                  }
                }
                """;

        Optional<WebhookPaymentEvent> result = adapter.parseWebhookPayload(payload);

        assertThat(result).isPresent();
        assertThat(result.get().orderId()).isEqualTo("order_only_1");
        assertThat(result.get().paymentId()).isNull();
        assertThat(result.get().eventType()).isEqualTo("order.paid");
    }

    @Test
    void parseWebhookPayload_ignoredEvent_returnsEmpty() {
        String payload = """
                {
                  "event":"payment.failed",
                  "payload":{
                    "payment":{
                      "entity":{
                        "id":"pay_fail_1",
                        "order_id":"order_fail_1"
                      }
                    }
                  }
                }
                """;

        assertThat(adapter.parseWebhookPayload(payload)).isEmpty();
    }

    @Test
    void parseWebhookPayload_missingPayloadNode_returnsEmpty() {
        String payload = "{\"event\":\"payment.captured\"}";

        assertThat(adapter.parseWebhookPayload(payload)).isEmpty();
    }

    @Test
    void parseWebhookPayload_missingEntities_returnsEmpty() {
        String payload = """
                {
                  "event":"payment.captured",
                  "payload":{}
                }
                """;

        assertThat(adapter.parseWebhookPayload(payload)).isEmpty();
    }

    @Test
    void parseWebhookPayload_paymentEntityWithoutOrderId_returnsEmpty() {
        String payload = """
                {
                  "event":"payment.captured",
                  "payload":{
                    "payment":{
                      "entity":{
                        "id":"pay_no_order"
                      }
                    }
                  }
                }
                """;

        assertThat(adapter.parseWebhookPayload(payload)).isEmpty();
    }

    @Test
    void parseWebhookPayload_entityWrapperWithoutEntityObject_returnsEmpty() {
        String payload = """
                {
                  "event":"payment.captured",
                  "payload":{
                    "payment":{
                      "entity":"not-an-object"
                    }
                  }
                }
                """;

        assertThat(adapter.parseWebhookPayload(payload)).isEmpty();
    }
}
