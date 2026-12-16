package com.hostyourevent.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doReturn;

import com.hostyourevent.config.RazorpayProperties;
import com.hostyourevent.config.UserPrincipal;
import com.hostyourevent.dtos.AddressRequest;
import com.hostyourevent.dtos.BookingResponse;
import com.hostyourevent.dtos.ConfirmPaymentRequest;
import com.hostyourevent.dtos.CreateBookingRequest;
import com.hostyourevent.dtos.CreateVenueRequest;
import com.hostyourevent.dtos.HallRequest;
import com.hostyourevent.dtos.InitiatePaymentResponse;
import com.hostyourevent.dtos.PricingRequest;
import com.hostyourevent.dtos.VenueResponse;
import com.hostyourevent.entity.AuthProvider;
import com.hostyourevent.entity.BookingStatus;
import com.hostyourevent.entity.PaymentStatus;
import com.hostyourevent.entity.Role;
import com.hostyourevent.entity.User;
import com.hostyourevent.exceptions.ApiException;
import com.hostyourevent.payment.CreateOrderRequest;
import com.hostyourevent.payment.CreateOrderResult;
import com.hostyourevent.payment.PaymentProvider;
import com.hostyourevent.payment.RazorpayPaymentGatewayAdapter;
import com.hostyourevent.repository.BookingRepository;
import com.hostyourevent.repository.PaymentRepository;
import com.hostyourevent.repository.UserRepository;
import com.hostyourevent.repository.VenueRepository;
import com.hostyourevent.support.RazorpayHmac;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

@SpringBootTest
class PaymentServiceTest {

    private static final Instant START = Instant.parse("2031-01-10T10:00:00Z");
    private static final Instant END = Instant.parse("2031-01-10T18:00:00Z");
    private static final String ORDER_ID = "order_pay_svc_1";

    @Autowired
    private PaymentService paymentService;

    @Autowired
    private BookingService bookingService;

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

    private User host;
    private User booker;
    private User otherUser;
    private UserPrincipal hostPrincipal;
    private UserPrincipal bookerPrincipal;
    private UserPrincipal otherPrincipal;
    private Long venueId;
    private Long hallId;
    private Long acceptedBookingId;

    @BeforeEach
    void setUp() {
        paymentRepository.deleteAll();
        bookingRepository.deleteAll();
        venueRepository.deleteAll();
        userRepository.deleteAll();

        host = seedUser("pay-host@example.com", Role.HOST, "Pay Host");
        booker = seedUser("pay-booker@example.com", Role.USER, "Pay Booker");
        otherUser = seedUser("pay-other@example.com", Role.USER, "Other");
        hostPrincipal = principal(host);
        bookerPrincipal = principal(booker);
        otherPrincipal = principal(otherUser);

        VenueResponse venue = venueService.create(hostPrincipal, createVenue());
        venueId = venue.getId();
        hallId = venue.getHalls().get(0).getId();

        BookingResponse requested = bookingService.create(
                bookerPrincipal, bookingRequest(venueId, hallId, START, END));
        BookingResponse accepted = bookingService.accept(hostPrincipal, requested.getId());
        acceptedBookingId = accepted.getId();

        doReturn(new CreateOrderResult(ORDER_ID, 150000L, "INR"))
                .when(paymentGateway)
                .createOrder(ArgumentMatchers.any(CreateOrderRequest.class));
    }

    @Test
    void initiate_whenAccepted_createsOrderUsingGateway() {
        InitiatePaymentResponse response = paymentService.initiate(bookerPrincipal, acceptedBookingId);

        assertThat(response.getProvider()).isEqualTo(PaymentProvider.RAZORPAY);
        assertThat(response.getKeyId()).isEqualTo(razorpayProperties.getKeyId());
        assertThat(response.getOrderId()).isEqualTo(ORDER_ID);
        assertThat(response.getAmount()).isEqualByComparingTo("1500.00");
        assertThat(response.getAmountPaise()).isEqualTo(150000L);
        assertThat(response.getCurrency()).isEqualTo("INR");
        assertThat(response.getBookingId()).isEqualTo(acceptedBookingId);

        InitiatePaymentResponse again = paymentService.initiate(bookerPrincipal, acceptedBookingId);
        assertThat(again.getOrderId()).isEqualTo(ORDER_ID);
    }

    @Test
    void initiate_whenRequested_conflict() {
        BookingResponse requested = bookingService.create(
                bookerPrincipal,
                bookingRequest(
                        venueId,
                        hallId,
                        Instant.parse("2031-02-01T10:00:00Z"),
                        Instant.parse("2031-02-01T12:00:00Z")));

        assertThatThrownBy(() -> paymentService.initiate(bookerPrincipal, requested.getId()))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.CONFLICT));
    }

    @Test
    void initiate_nonBooker_forbidden() {
        assertThatThrownBy(() -> paymentService.initiate(otherPrincipal, acceptedBookingId))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
    }

    @Test
    void confirm_validSignature_marksPaidAndConfirmed() {
        paymentService.initiate(bookerPrincipal, acceptedBookingId);

        String paymentId = "pay_valid_1";
        String signature = RazorpayHmac.paymentSignature(
                ORDER_ID, paymentId, razorpayProperties.getKeySecret());

        BookingResponse confirmed =
                paymentService.confirm(bookerPrincipal, acceptedBookingId, confirmRequest(paymentId, signature));

        assertThat(confirmed.getStatus()).isEqualTo(BookingStatus.CONFIRMED);
        assertThat(confirmed.getPayment()).isNotNull();
        assertThat(confirmed.getPayment().getStatus()).isEqualTo(PaymentStatus.PAID);
        assertThat(confirmed.getPayment().getProvider()).isEqualTo(PaymentProvider.RAZORPAY);
        assertThat(confirmed.getPayment().getPaymentId()).isEqualTo(paymentId);
        assertThat(confirmed.getPayment().getOrderId()).isEqualTo(ORDER_ID);
    }

    @Test
    void confirm_invalidSignature_badRequest() {
        paymentService.initiate(bookerPrincipal, acceptedBookingId);

        assertThatThrownBy(() -> paymentService.confirm(
                        bookerPrincipal,
                        acceptedBookingId,
                        confirmRequest("pay_bad", "not-a-valid-signature")))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    ApiException api = (ApiException) ex;
                    assertThat(api.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(api.getMessage()).contains("Invalid payment signature");
                });
    }

    @Test
    void confirm_idempotentForSamePaymentId() {
        paymentService.initiate(bookerPrincipal, acceptedBookingId);
        String paymentId = "pay_idem_1";
        String signature = RazorpayHmac.paymentSignature(
                ORDER_ID, paymentId, razorpayProperties.getKeySecret());

        BookingResponse first =
                paymentService.confirm(bookerPrincipal, acceptedBookingId, confirmRequest(paymentId, signature));
        BookingResponse second =
                paymentService.confirm(bookerPrincipal, acceptedBookingId, confirmRequest(paymentId, signature));

        assertThat(first.getStatus()).isEqualTo(BookingStatus.CONFIRMED);
        assertThat(second.getStatus()).isEqualTo(BookingStatus.CONFIRMED);
        assertThat(second.getPayment().getPaymentId()).isEqualTo(paymentId);
    }

    @Test
    void handleWebhook_validSignature_confirmsBooking() {
        paymentService.initiate(bookerPrincipal, acceptedBookingId);

        String payload = """
                {"event":"payment.captured","payload":{"payment":{"entity":{"id":"pay_wh_1","order_id":"%s"}}}}
                """.formatted(ORDER_ID).trim();
        String signature = RazorpayHmac.webhookSignature(payload, razorpayProperties.getWebhookSecret());

        paymentService.handleWebhook(payload, signature);

        BookingResponse booking = bookingService.get(bookerPrincipal, acceptedBookingId);
        assertThat(booking.getStatus()).isEqualTo(BookingStatus.CONFIRMED);
        assertThat(booking.getPayment().getStatus()).isEqualTo(PaymentStatus.PAID);
        assertThat(booking.getPayment().getProvider()).isEqualTo(PaymentProvider.RAZORPAY);
        assertThat(booking.getPayment().getOrderId()).isEqualTo(ORDER_ID);
        assertThat(booking.getPayment().getPaymentId()).isEqualTo("pay_wh_1");
    }

    @Test
    void handleWebhook_invalidSignature_badRequest() {
        assertThatThrownBy(() -> paymentService.handleWebhook("{\"event\":\"payment.captured\"}", "bad-sig"))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
    }

    @Test
    void handleWebhook_ignoredEvent_noop() {
        paymentService.initiate(bookerPrincipal, acceptedBookingId);
        String payload = "{\"event\":\"payment.failed\",\"payload\":{}}";
        String signature = RazorpayHmac.webhookSignature(payload, razorpayProperties.getWebhookSecret());

        paymentService.handleWebhook(payload, signature);

        BookingResponse booking = bookingService.get(bookerPrincipal, acceptedBookingId);
        assertThat(booking.getStatus()).isEqualTo(BookingStatus.ACCEPTED);
    }

    private ConfirmPaymentRequest confirmRequest(String paymentId, String signature) {
        ConfirmPaymentRequest request = new ConfirmPaymentRequest();
        request.setOrderId(ORDER_ID);
        request.setPaymentId(paymentId);
        request.setSignature(signature);
        return request;
    }

    private CreateBookingRequest bookingRequest(Long venueId, Long hallId, Instant start, Instant end) {
        CreateBookingRequest request = new CreateBookingRequest();
        request.setVenueId(venueId);
        request.setHallIds(List.of(hallId));
        request.setStartDateTime(start);
        request.setEndDateTime(end);
        request.setGuestCount(20);
        return request;
    }

    private CreateVenueRequest createVenue() {
        CreateVenueRequest request = new CreateVenueRequest();
        request.setName("Pay Venue");
        AddressRequest address = new AddressRequest();
        address.setStreet("9 Pay St");
        address.setCity("Austin");
        address.setState("TX");
        address.setCountry("US");
        address.setPincode("78701");
        address.setEmail("pay-venue@example.com");
        address.setPhone("555-0199");
        request.setAddress(address);

        HallRequest hall = new HallRequest();
        hall.setName("Main");
        hall.setCapacity(100);
        hall.setActivities(List.of("Wedding"));
        hall.setOfferings(List.of("Catering"));
        PricingRequest pricing = new PricingRequest();
        pricing.setAmount(new BigDecimal("1500.00"));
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
