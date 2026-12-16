package com.hostyourevent.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
import com.hostyourevent.entity.Role;
import com.hostyourevent.entity.User;
import com.hostyourevent.exceptions.ApiException;
import com.hostyourevent.repository.BookingRepository;
import com.hostyourevent.repository.PaymentRepository;
import com.hostyourevent.repository.UserRepository;
import com.hostyourevent.repository.VenueRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;

@SpringBootTest
class BookingServiceTest {

    private static final Instant START = Instant.parse("2030-06-01T10:00:00Z");
    private static final Instant END = Instant.parse("2030-06-01T18:00:00Z");

    @Autowired
    private BookingService bookingService;

    @Autowired
    private VenueService venueService;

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

    private User host;
    private User otherHost;
    private User admin;
    private User booker;
    private UserPrincipal hostPrincipal;
    private UserPrincipal otherHostPrincipal;
    private UserPrincipal adminPrincipal;
    private UserPrincipal bookerPrincipal;
    private VenueResponse venue;
    private Long hallId;
    private Long secondHallId;

    @BeforeEach
    void setUp() {
        paymentRepository.deleteAll();
        bookingRepository.deleteAll();
        venueRepository.deleteAll();
        userRepository.deleteAll();

        host = seedUser("book-svc-host@example.com", Role.HOST, "Host One");
        otherHost = seedUser("book-svc-other@example.com", Role.HOST, "Host Two");
        admin = seedUser("book-svc-admin@example.com", Role.ADMIN, "Admin");
        booker = seedUser("book-svc-user@example.com", Role.USER, "Booker");

        hostPrincipal = principal(host);
        otherHostPrincipal = principal(otherHost);
        adminPrincipal = principal(admin);
        bookerPrincipal = principal(booker);

        venue = venueService.create(hostPrincipal, createVenue("Ballroom Venue", 80, 40));
        hallId = venue.getHalls().get(0).getId();
        secondHallId = venue.getHalls().get(1).getId();
    }

    @Test
    void create_happyPath_persistsRequestedWithHalls() {
        BookingResponse created = bookingService.create(
                bookerPrincipal, bookingRequest(venue.getId(), List.of(hallId), 50, START, END));

        assertThat(created.getStatus()).isEqualTo(BookingStatus.REQUESTED);
        assertThat(created.getVenueId()).isEqualTo(venue.getId());
        assertThat(created.getBookerId()).isEqualTo(booker.getId());
        assertThat(created.getHallIds()).containsExactly(hallId);
        assertThat(created.getGuestCount()).isEqualTo(50);
        assertThat(created.getPayment()).isNull();

        BookingResponse fetched = bookingService.get(bookerPrincipal, created.getId());
        assertThat(fetched.getId()).isEqualTo(created.getId());
        assertThat(fetched.getNotes()).isEqualTo("Birthday");
    }

    @Test
    void create_inactiveVenue_badRequest() {
        venueService.softDelete(hostPrincipal, venue.getId());

        assertThatThrownBy(() -> bookingService.create(
                        bookerPrincipal, bookingRequest(venue.getId(), List.of(hallId), 10, START, END)))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    ApiException api = (ApiException) ex;
                    assertThat(api.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(api.getMessage()).contains("not bookable");
                });
    }

    @Test
    void create_guestCountExceedsCapacitySum_badRequest() {
        assertThatThrownBy(() -> bookingService.create(
                        bookerPrincipal,
                        bookingRequest(venue.getId(), List.of(hallId, secondHallId), 121, START, END)))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
    }

    @Test
    void create_multiHallWithinCapacity_ok() {
        BookingResponse created = bookingService.create(
                bookerPrincipal,
                bookingRequest(venue.getId(), List.of(hallId, secondHallId), 120, START, END));

        assertThat(created.getHallIds()).containsExactlyInAnyOrder(hallId, secondHallId);
        assertThat(created.getGuestCount()).isEqualTo(120);
    }

    @Test
    void create_overlappingBlockingBooking_conflict() {
        bookingService.create(bookerPrincipal, bookingRequest(venue.getId(), List.of(hallId), 10, START, END));

        assertThatThrownBy(() -> bookingService.create(
                        bookerPrincipal,
                        bookingRequest(
                                venue.getId(),
                                List.of(hallId),
                                5,
                                Instant.parse("2030-06-01T12:00:00Z"),
                                Instant.parse("2030-06-01T20:00:00Z"))))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.CONFLICT));
    }

    @Test
    void create_afterRejected_allowsSameSlot() {
        BookingResponse first = bookingService.create(
                bookerPrincipal, bookingRequest(venue.getId(), List.of(hallId), 10, START, END));
        bookingService.reject(hostPrincipal, first.getId());

        BookingResponse second = bookingService.create(
                bookerPrincipal, bookingRequest(venue.getId(), List.of(hallId), 8, START, END));

        assertThat(second.getStatus()).isEqualTo(BookingStatus.REQUESTED);
        assertThat(second.getId()).isNotEqualTo(first.getId());
    }

    @Test
    void accept_byOwner_transitionsToAccepted() {
        BookingResponse created = bookingService.create(
                bookerPrincipal, bookingRequest(venue.getId(), List.of(hallId), 10, START, END));

        BookingResponse accepted = bookingService.accept(hostPrincipal, created.getId());

        assertThat(accepted.getStatus()).isEqualTo(BookingStatus.ACCEPTED);
    }

    @Test
    void accept_byOtherHost_forbidden() {
        BookingResponse created = bookingService.create(
                bookerPrincipal, bookingRequest(venue.getId(), List.of(hallId), 10, START, END));

        assertThatThrownBy(() -> bookingService.accept(otherHostPrincipal, created.getId()))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
    }

    @Test
    void accept_whenNotRequested_conflict() {
        BookingResponse created = bookingService.create(
                bookerPrincipal, bookingRequest(venue.getId(), List.of(hallId), 10, START, END));
        bookingService.accept(hostPrincipal, created.getId());

        assertThatThrownBy(() -> bookingService.accept(hostPrincipal, created.getId()))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.CONFLICT));
    }

    @Test
    void reject_byOwner_transitionsToRejected() {
        BookingResponse created = bookingService.create(
                bookerPrincipal, bookingRequest(venue.getId(), List.of(hallId), 10, START, END));

        BookingResponse rejected = bookingService.reject(hostPrincipal, created.getId());

        assertThat(rejected.getStatus()).isEqualTo(BookingStatus.REJECTED);
    }

    @Test
    void reject_byBooker_forbidden() {
        BookingResponse created = bookingService.create(
                bookerPrincipal, bookingRequest(venue.getId(), List.of(hallId), 10, START, END));

        assertThatThrownBy(() -> bookingService.reject(bookerPrincipal, created.getId()))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
    }

    @Test
    void listManaged_userForbidden_hostScoped_adminFilters_defaultRequested() {
        VenueResponse otherVenue = venueService.create(otherHostPrincipal, createVenue("Other Place", 30));
        Long otherHallId = otherVenue.getHalls().get(0).getId();

        BookingResponse mineRequested = bookingService.create(
                bookerPrincipal, bookingRequest(venue.getId(), List.of(hallId), 10, START, END));
        BookingResponse mineAccepted = bookingService.create(
                bookerPrincipal,
                bookingRequest(
                        venue.getId(),
                        List.of(secondHallId),
                        5,
                        Instant.parse("2030-07-01T10:00:00Z"),
                        Instant.parse("2030-07-01T12:00:00Z")));
        bookingService.accept(hostPrincipal, mineAccepted.getId());

        bookingService.create(
                bookerPrincipal,
                bookingRequest(
                        otherVenue.getId(),
                        List.of(otherHallId),
                        5,
                        Instant.parse("2030-08-01T10:00:00Z"),
                        Instant.parse("2030-08-01T12:00:00Z")));

        assertThatThrownBy(() -> bookingService.listManaged(
                        bookerPrincipal, null, null, null, null, null, null, PageRequest.of(0, 20)))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));

        assertThat(bookingService
                        .listManaged(hostPrincipal, null, null, null, null, null, null, PageRequest.of(0, 20))
                        .getContent())
                .extracting(BookingResponse::getId)
                .containsExactly(mineRequested.getId());

        assertThatThrownBy(() -> bookingService.listManaged(
                        hostPrincipal,
                        otherHost.getId(),
                        null,
                        null,
                        null,
                        null,
                        null,
                        PageRequest.of(0, 20)))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));

        assertThat(bookingService
                        .listManaged(
                                adminPrincipal,
                                host.getId(),
                                null,
                                null,
                                null,
                                null,
                                null,
                                PageRequest.of(0, 20))
                        .getTotalElements())
                .isEqualTo(1);

        assertThat(bookingService
                        .listManaged(
                                adminPrincipal,
                                null,
                                null,
                                null,
                                null,
                                null,
                                BookingStatus.ACCEPTED,
                                PageRequest.of(0, 20))
                        .getContent())
                .extracting(BookingResponse::getId)
                .containsExactly(mineAccepted.getId());

        assertThat(bookingService
                        .listManaged(
                                adminPrincipal,
                                null,
                                "Ballroom",
                                mineRequested.getId(),
                                hallId,
                                venue.getId(),
                                BookingStatus.REQUESTED,
                                PageRequest.of(0, 20))
                        .getTotalElements())
                .isEqualTo(1);
    }

    private CreateBookingRequest bookingRequest(
            Long venueId, List<Long> hallIds, int guests, Instant start, Instant end) {
        CreateBookingRequest request = new CreateBookingRequest();
        request.setVenueId(venueId);
        request.setHallIds(hallIds);
        request.setStartDateTime(start);
        request.setEndDateTime(end);
        request.setGuestCount(guests);
        request.setNotes("Birthday");
        return request;
    }

    private CreateVenueRequest createVenue(String name, int... capacities) {
        CreateVenueRequest request = new CreateVenueRequest();
        request.setName(name);
        AddressRequest address = new AddressRequest();
        address.setStreet("1 Main St");
        address.setCity("Austin");
        address.setState("TX");
        address.setCountry("US");
        address.setPincode("78701");
        address.setEmail("venue@example.com");
        address.setPhone("555-0100");
        request.setAddress(address);

        java.util.ArrayList<HallRequest> halls = new java.util.ArrayList<>();
        for (int i = 0; i < capacities.length; i++) {
            HallRequest hall = new HallRequest();
            hall.setName("Hall-" + (i + 1));
            hall.setCapacity(capacities[i]);
            hall.setActivities(List.of("Event"));
            hall.setOfferings(List.of("AV"));
            PricingRequest pricing = new PricingRequest();
            pricing.setAmount(new BigDecimal("100.00"));
            pricing.setCurrency("INR");
            hall.setPricing(pricing);
            halls.add(hall);
        }
        request.setHalls(halls);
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
