package com.hostyourevent.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doReturn;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hostyourevent.config.RazorpayProperties;
import com.hostyourevent.config.UserPrincipal;
import com.hostyourevent.dtos.AddressRequest;
import com.hostyourevent.dtos.BookingResponse;
import com.hostyourevent.dtos.CreateBookingRequest;
import com.hostyourevent.dtos.CreateVenueRequest;
import com.hostyourevent.dtos.HallRequest;
import com.hostyourevent.dtos.PricingRequest;
import com.hostyourevent.dtos.VenueResponse;
import com.hostyourevent.entity.AuthProvider;
import com.hostyourevent.entity.BookingStatus;
import com.hostyourevent.entity.PaymentStatus;
import com.hostyourevent.entity.Role;
import com.hostyourevent.entity.User;
import com.hostyourevent.repository.BookingRepository;
import com.hostyourevent.repository.PaymentRepository;
import com.hostyourevent.repository.UserRepository;
import com.hostyourevent.repository.VenueRepository;
import com.hostyourevent.payment.CreateOrderRequest;
import com.hostyourevent.payment.CreateOrderResult;
import com.hostyourevent.payment.RazorpayPaymentGatewayAdapter;
import com.hostyourevent.service.BookingService;
import com.hostyourevent.service.PaymentService;
import com.hostyourevent.service.VenueService;
import com.hostyourevent.support.RazorpayHmac;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class RazorpayWebhookControllerTest {

    private static final String ORDER_ID = "order_webhook_1";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private BookingService bookingService;

    @Autowired
    private PaymentService paymentService;

    @Autowired
    private VenueService venueService;

    @Autowired
    private RazorpayProperties razorpayProperties;

    @Autowired
    private PaymentRepository paymentRepository;

    @Autowired
    private BookingRepository bookingRepository;

    @Autowired
    private VenueRepository venueRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @MockitoSpyBean
    private RazorpayPaymentGatewayAdapter paymentGateway;

    private UserPrincipal bookerPrincipal;
    private Long acceptedBookingId;

    @BeforeEach
    void setUp() {
        paymentRepository.deleteAll();
        bookingRepository.deleteAll();
        venueRepository.deleteAll();
        userRepository.deleteAll();

        User host = seedUser("wh-host@example.com", Role.HOST, "WH Host");
        User booker = seedUser("wh-booker@example.com", Role.USER, "WH Booker");
        UserPrincipal hostPrincipal = principal(host);
        bookerPrincipal = principal(booker);

        VenueResponse venue = venueService.create(hostPrincipal, createVenue());
        Long hallId = venue.getHalls().get(0).getId();

        BookingResponse requested = bookingService.create(
                bookerPrincipal,
                bookingRequest(
                        venue.getId(),
                        hallId,
                        Instant.parse("2032-03-01T10:00:00Z"),
                        Instant.parse("2032-03-01T14:00:00Z")));
        acceptedBookingId = bookingService.accept(hostPrincipal, requested.getId()).getId();

        doReturn(new CreateOrderResult(ORDER_ID, 10000L, "INR"))
                .when(paymentGateway)
                .createOrder(ArgumentMatchers.any(CreateOrderRequest.class));

        paymentService.initiate(bookerPrincipal, acceptedBookingId);
    }

    @Test
    void webhook_validSignatureWithoutAuth_confirmsBooking() throws Exception {
        String payload = """
                {"event":"order.paid","payload":{"payment":{"entity":{"id":"pay_wh_ctrl","order_id":"%s"}}}}
                """.formatted(ORDER_ID).trim();
        String signature = RazorpayHmac.webhookSignature(payload, razorpayProperties.getWebhookSecret());

        mockMvc.perform(post("/webhooks/razorpay")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Razorpay-Signature", signature)
                        .content(payload))
                .andExpect(status().isOk());

        BookingResponse booking = bookingService.get(bookerPrincipal, acceptedBookingId);
        assertThat(booking.getStatus()).isEqualTo(BookingStatus.CONFIRMED);
        assertThat(booking.getPayment().getStatus()).isEqualTo(PaymentStatus.PAID);
        assertThat(booking.getPayment().getPaymentId()).isEqualTo("pay_wh_ctrl");
    }

    @Test
    void webhook_invalidSignature_returns400() throws Exception {
        mockMvc.perform(post("/webhooks/razorpay")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Razorpay-Signature", "invalid")
                        .content("{\"event\":\"payment.captured\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void webhook_missingSignature_returns400() throws Exception {
        mockMvc.perform(post("/webhooks/razorpay")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"event\":\"payment.captured\"}"))
                .andExpect(status().isBadRequest());
    }

    private CreateBookingRequest bookingRequest(Long venueId, Long hallId, Instant start, Instant end) {
        CreateBookingRequest request = new CreateBookingRequest();
        request.setVenueId(venueId);
        request.setHallIds(List.of(hallId));
        request.setStartDateTime(start);
        request.setEndDateTime(end);
        request.setGuestCount(10);
        return request;
    }

    private CreateVenueRequest createVenue() {
        CreateVenueRequest request = new CreateVenueRequest();
        request.setName("Webhook Venue");
        AddressRequest address = new AddressRequest();
        address.setStreet("1 WH St");
        address.setCity("Austin");
        address.setState("TX");
        address.setCountry("US");
        address.setPincode("78701");
        address.setEmail("wh@example.com");
        address.setPhone("555-0111");
        request.setAddress(address);

        HallRequest hall = new HallRequest();
        hall.setName("Main");
        hall.setCapacity(50);
        hall.setActivities(List.of("Party"));
        hall.setOfferings(List.of("Bar"));
        PricingRequest pricing = new PricingRequest();
        pricing.setAmount(new BigDecimal("100.00"));
        pricing.setCurrency("INR");
        hall.setPricing(pricing);
        request.setHalls(List.of(hall));
        return request;
    }

    private User seedUser(String email, Role role, String fullName) {
        User seeded = new User();
        seeded.setEmail(email);
        seeded.setPasswordHash(passwordEncoder.encode("password123"));
        seeded.setRole(role);
        seeded.setFullName(fullName);
        seeded.setAuthProvider(AuthProvider.LOCAL);
        return userRepository.save(seeded);
    }

    private static UserPrincipal principal(User user) {
        return new UserPrincipal(user.getId(), user.getEmail(), user.getRole());
    }
}
