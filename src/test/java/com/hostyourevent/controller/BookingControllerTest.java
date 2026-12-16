package com.hostyourevent.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doReturn;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hostyourevent.config.RazorpayProperties;
import com.hostyourevent.entity.AuthProvider;
import com.hostyourevent.entity.Role;
import com.hostyourevent.entity.User;
import com.hostyourevent.repository.BookingRepository;
import com.hostyourevent.repository.PaymentRepository;
import com.hostyourevent.repository.UserRepository;
import com.hostyourevent.repository.VenueRepository;
import com.hostyourevent.payment.CreateOrderRequest;
import com.hostyourevent.payment.CreateOrderResult;
import com.hostyourevent.payment.RazorpayPaymentGatewayAdapter;
import com.hostyourevent.service.JwtService;
import com.hostyourevent.support.RazorpayHmac;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest
@AutoConfigureMockMvc
class BookingControllerTest {

    private static final Instant START = Instant.parse("2033-05-01T10:00:00Z");
    private static final Instant END = Instant.parse("2033-05-01T18:00:00Z");
    private static final String ORDER_ID = "order_booking_ctrl_1";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private VenueRepository venueRepository;

    @Autowired
    private BookingRepository bookingRepository;

    @Autowired
    private PaymentRepository paymentRepository;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JsonMapper jsonMapper;

    @Autowired
    private RazorpayProperties razorpayProperties;

    @MockitoSpyBean
    private RazorpayPaymentGatewayAdapter paymentGateway;

    private User host;
    private User otherHost;
    private User admin;
    private User booker;
    private String hostToken;
    private String otherHostToken;
    private String adminToken;
    private String bookerToken;
    private String userToken;
    private Long venueId;
    private Long hallId;
    private Long secondHallId;

    @BeforeEach
    void setUp() throws Exception {
        paymentRepository.deleteAll();
        bookingRepository.deleteAll();
        venueRepository.deleteAll();
        userRepository.deleteAll();

        host = seedUser("bk-host@example.com", Role.HOST, "Host One");
        otherHost = seedUser("bk-other-host@example.com", Role.HOST, "Host Two");
        admin = seedUser("bk-admin@example.com", Role.ADMIN, "Admin");
        booker = seedUser("bk-booker@example.com", Role.USER, "Booker Name");
        User plainUser = seedUser("bk-user@example.com", Role.USER, "Plain User");

        hostToken = jwtService.createAccessToken(host);
        otherHostToken = jwtService.createAccessToken(otherHost);
        adminToken = jwtService.createAccessToken(admin);
        bookerToken = jwtService.createAccessToken(booker);
        userToken = jwtService.createAccessToken(plainUser);

        JsonNode venue = createVenue(hostToken, "Ctrl Venue", 100, 50);
        venueId = venue.get("id").asLong();
        hallId = venue.get("halls").get(0).get("id").asLong();
        secondHallId = venue.get("halls").get(1).get("id").asLong();

        doReturn(new CreateOrderResult(ORDER_ID, 250000L, "INR"))
                .when(paymentGateway)
                .createOrder(ArgumentMatchers.any(CreateOrderRequest.class));
    }

    @Test
    void create_happyPath_returns201() throws Exception {
        mockMvc.perform(post("/bookings")
                        .header(HttpHeaders.AUTHORIZATION, bearer(bookerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bookingBody(venueId, hallId, 40, START, END)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("REQUESTED"))
                .andExpect(jsonPath("$.venueId").value(venueId.intValue()))
                .andExpect(jsonPath("$.bookerId").value(booker.getId().intValue()))
                .andExpect(jsonPath("$.hallIds[0]").value(hallId.intValue()))
                .andExpect(jsonPath("$.guestCount").value(40))
                .andExpect(jsonPath("$.notes").value("Party"))
                .andExpect(jsonPath("$.payment").doesNotExist());
    }

    @Test
    void create_inactiveVenue_returns400() throws Exception {
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .patch("/venues/" + venueId + "/status")
                        .header(HttpHeaders.AUTHORIZATION, bearer(hostToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"INACTIVE\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/bookings")
                        .header(HttpHeaders.AUTHORIZATION, bearer(bookerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bookingBody(venueId, hallId, 10, START, END)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Venue is not bookable"));
    }

    @Test
    void create_capacityExceeded_returns400() throws Exception {
        mockMvc.perform(post("/bookings")
                        .header(HttpHeaders.AUTHORIZATION, bearer(bookerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bookingBodyMulti(venueId, hallId, secondHallId, 151, START, END)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void create_overlap_returns409() throws Exception {
        createBooking(bookerToken, venueId, hallId, 10, START, END);

        mockMvc.perform(post("/bookings")
                        .header(HttpHeaders.AUTHORIZATION, bearer(bookerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bookingBody(
                                venueId,
                                hallId,
                                5,
                                Instant.parse("2033-05-01T12:00:00Z"),
                                Instant.parse("2033-05-01T16:00:00Z"))))
                .andExpect(status().isConflict());
    }

    @Test
    void get_mine_andOwnership() throws Exception {
        Long bookingId = createBooking(bookerToken, venueId, hallId, 10, START, END);

        mockMvc.perform(get("/bookings/" + bookingId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(bookerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(bookingId.intValue()));

        mockMvc.perform(get("/bookings/" + bookingId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(hostToken)))
                .andExpect(status().isOk());

        mockMvc.perform(get("/bookings/" + bookingId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(otherHostToken)))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/bookings/mine")
                        .header(HttpHeaders.AUTHORIZATION, bearer(bookerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(bookingId.intValue()));
    }

    @Test
    void acceptReject_ownershipAndTransitions() throws Exception {
        Long bookingId = createBooking(bookerToken, venueId, hallId, 10, START, END);

        mockMvc.perform(post("/bookings/" + bookingId + "/accept")
                        .header(HttpHeaders.AUTHORIZATION, bearer(otherHostToken)))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/bookings/" + bookingId + "/accept")
                        .header(HttpHeaders.AUTHORIZATION, bearer(bookerToken)))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/bookings/" + bookingId + "/accept")
                        .header(HttpHeaders.AUTHORIZATION, bearer(hostToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACCEPTED"));

        mockMvc.perform(post("/bookings/" + bookingId + "/reject")
                        .header(HttpHeaders.AUTHORIZATION, bearer(hostToken)))
                .andExpect(status().isConflict());

        Long rejectId = createBooking(
                bookerToken,
                venueId,
                secondHallId,
                5,
                Instant.parse("2033-06-01T10:00:00Z"),
                Instant.parse("2033-06-01T12:00:00Z"));

        mockMvc.perform(post("/bookings/" + rejectId + "/reject")
                        .header(HttpHeaders.AUTHORIZATION, bearer(hostToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"));
    }

    @Test
    void manage_userForbidden_hostScoped_adminFilters_defaultRequested() throws Exception {
        Long requestedId = createBooking(bookerToken, venueId, hallId, 10, START, END);
        Long acceptedId = createBooking(
                bookerToken,
                venueId,
                secondHallId,
                5,
                Instant.parse("2033-07-01T10:00:00Z"),
                Instant.parse("2033-07-01T12:00:00Z"));
        mockMvc.perform(post("/bookings/" + acceptedId + "/accept")
                        .header(HttpHeaders.AUTHORIZATION, bearer(hostToken)))
                .andExpect(status().isOk());

        JsonNode otherVenue = createVenue(otherHostToken, "Other Ctrl Venue", 40);
        Long otherVenueId = otherVenue.get("id").asLong();
        Long otherHallId = otherVenue.get("halls").get(0).get("id").asLong();
        createBooking(
                bookerToken,
                otherVenueId,
                otherHallId,
                5,
                Instant.parse("2033-08-01T10:00:00Z"),
                Instant.parse("2033-08-01T12:00:00Z"));

        mockMvc.perform(get("/bookings/manage")
                        .header(HttpHeaders.AUTHORIZATION, bearer(userToken)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        mockMvc.perform(get("/bookings/manage")
                        .header(HttpHeaders.AUTHORIZATION, bearer(hostToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(requestedId.intValue()))
                .andExpect(jsonPath("$.content[0].status").value("REQUESTED"));

        mockMvc.perform(get("/bookings/manage")
                        .param("hostId", String.valueOf(otherHost.getId()))
                        .header(HttpHeaders.AUTHORIZATION, bearer(hostToken)))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/bookings/manage")
                        .param("hostId", String.valueOf(host.getId()))
                        .header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));

        mockMvc.perform(get("/bookings/manage")
                        .param("status", "ACCEPTED")
                        .param("venueId", String.valueOf(venueId))
                        .param("hallId", String.valueOf(secondHallId))
                        .param("bookingId", String.valueOf(acceptedId))
                        .param("name", "Ctrl")
                        .header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(acceptedId.intValue()));
    }

    @Test
    void payment_initiateConfirm_signatureAndIdempotent() throws Exception {
        Long bookingId = createBooking(bookerToken, venueId, hallId, 10, START, END);

        mockMvc.perform(post("/bookings/" + bookingId + "/payments/initiate")
                        .header(HttpHeaders.AUTHORIZATION, bearer(bookerToken)))
                .andExpect(status().isConflict());

        mockMvc.perform(post("/bookings/" + bookingId + "/accept")
                        .header(HttpHeaders.AUTHORIZATION, bearer(hostToken)))
                .andExpect(status().isOk());

        mockMvc.perform(post("/bookings/" + bookingId + "/payments/initiate")
                        .header(HttpHeaders.AUTHORIZATION, bearer(bookerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.provider").value("RAZORPAY"))
                .andExpect(jsonPath("$.orderId").value(ORDER_ID))
                .andExpect(jsonPath("$.keyId").value(razorpayProperties.getKeyId()))
                .andExpect(jsonPath("$.amount").value(2500.0))
                .andExpect(jsonPath("$.amountPaise").value(250000))
                .andExpect(jsonPath("$.currency").value("INR"));

        String paymentId = "pay_ctrl_1";
        String goodSignature = RazorpayHmac.paymentSignature(
                ORDER_ID, paymentId, razorpayProperties.getKeySecret());

        mockMvc.perform(post("/bookings/" + bookingId + "/payments/confirm")
                        .header(HttpHeaders.AUTHORIZATION, bearer(bookerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "orderId":"%s",
                                  "paymentId":"%s",
                                  "signature":"bad-signature"
                                }
                                """.formatted(ORDER_ID, paymentId)))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/bookings/" + bookingId + "/payments/confirm")
                        .header(HttpHeaders.AUTHORIZATION, bearer(bookerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "orderId":"%s",
                                  "paymentId":"%s",
                                  "signature":"%s"
                                }
                                """.formatted(ORDER_ID, paymentId, goodSignature)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.payment.status").value("PAID"))
                .andExpect(jsonPath("$.payment.provider").value("RAZORPAY"))
                .andExpect(jsonPath("$.payment.paymentId").value(paymentId))
                .andExpect(jsonPath("$.payment.orderId").value(ORDER_ID));

        mockMvc.perform(post("/bookings/" + bookingId + "/payments/confirm")
                        .header(HttpHeaders.AUTHORIZATION, bearer(bookerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "orderId":"%s",
                                  "paymentId":"%s",
                                  "signature":"%s"
                                }
                                """.formatted(ORDER_ID, paymentId, goodSignature)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"));
    }

    @Test
    void pricingPut_ownerOk_otherHostForbidden() throws Exception {
        mockMvc.perform(put("/venues/" + venueId + "/halls/" + hallId + "/pricing")
                        .header(HttpHeaders.AUTHORIZATION, bearer(otherHostToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"amount":999.00,"currency":"INR"}
                                """))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/venues/" + venueId + "/halls/" + hallId + "/pricing")
                        .header(HttpHeaders.AUTHORIZATION, bearer(hostToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"amount":999.00,"currency":"INR"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.amount").value(999.0))
                .andExpect(jsonPath("$.currency").value("INR"))
                .andExpect(jsonPath("$.id").isNumber());
    }

    @Test
    void unauthenticated_returns401() throws Exception {
        mockMvc.perform(get("/bookings/mine"))
                .andExpect(status().isUnauthorized());
    }

    private Long createBooking(
            String token, Long venueId, Long hallId, int guests, Instant start, Instant end) throws Exception {
        MvcResult result = mockMvc.perform(post("/bookings")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bookingBody(venueId, hallId, guests, start, end)))
                .andExpect(status().isCreated())
                .andReturn();
        return jsonMapper.readTree(result.getResponse().getContentAsByteArray()).get("id").asLong();
    }

    private JsonNode createVenue(String token, String name, int... capacities) throws Exception {
        StringBuilder hallsJson = new StringBuilder();
        for (int i = 0; i < capacities.length; i++) {
            if (i > 0) {
                hallsJson.append(',');
            }
            String amount = i == 0 ? "2500.00" : "100.00";
            hallsJson.append("""
                    {
                      "name":"Hall-%d",
                      "capacity":%d,
                      "activities":["Event"],
                      "offerings":["AV"],
                      "pricing":{"amount":%s,"currency":"INR"}
                    }
                    """.formatted(i + 1, capacities[i], amount));
        }

        MvcResult result = mockMvc.perform(post("/venues")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name":"%s",
                                  "address":{
                                    "street":"1 Main St",
                                    "city":"Austin",
                                    "state":"TX",
                                    "country":"US",
                                    "pincode":"78701",
                                    "email":"venue@example.com",
                                    "phone":"555-0100"
                                  },
                                  "halls":[%s]
                                }
                                """.formatted(name, hallsJson)))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode body = jsonMapper.readTree(result.getResponse().getContentAsByteArray());
        assertThat(body.get("halls").size()).isEqualTo(capacities.length);
        return body;
    }

    private static String bookingBody(Long venueId, Long hallId, int guests, Instant start, Instant end) {
        return """
                {
                  "venueId":%d,
                  "hallIds":[%d],
                  "startDateTime":"%s",
                  "endDateTime":"%s",
                  "guestCount":%d,
                  "notes":"Party"
                }
                """.formatted(venueId, hallId, start, end, guests);
    }

    private static String bookingBodyMulti(
            Long venueId, Long hall1, Long hall2, int guests, Instant start, Instant end) {
        return """
                {
                  "venueId":%d,
                  "hallIds":[%d,%d],
                  "startDateTime":"%s",
                  "endDateTime":"%s",
                  "guestCount":%d
                }
                """.formatted(venueId, hall1, hall2, start, end, guests);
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

    private static String bearer(String token) {
        return "Bearer " + token;
    }
}
