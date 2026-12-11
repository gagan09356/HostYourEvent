package com.hostyourevent.entity;

import static org.assertj.core.api.Assertions.assertThat;

import com.hostyourevent.repository.UserRepository;
import com.hostyourevent.repository.VenueRepository;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;

@SpringBootTest
class BaseModelPersistenceTest {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private VenueRepository venueRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @BeforeEach
    void setUp() {
        venueRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    void persistUser_setsCreatedAtAndUpdatedAt() {
        Instant before = Instant.now().minus(1, ChronoUnit.SECONDS);

        User saved = userRepository.save(newUser("user-ts@example.com"));

        Instant after = Instant.now().plus(1, ChronoUnit.SECONDS);
        assertThat(saved.getCreatedAt()).isNotNull();
        assertThat(saved.getUpdatedAt()).isNotNull();
        assertThat(saved.getCreatedAt()).isEqualTo(saved.getUpdatedAt());
        assertThat(saved.getCreatedAt()).isBetween(before, after);
    }

    @Test
    void persistVenueAndHall_setsCreatedAtAndUpdatedAt() {
        User owner = userRepository.save(newUser("owner-ts@example.com"));

        Venue venue = new Venue();
        venue.setName("Timestamp Venue");
        venue.setAddress(address("1 Main St", "Downtown"));
        venue.setOwner(owner);

        Hall hall = new Hall();
        hall.setName("Main");
        hall.setCapacity(50);
        Pricing pricing = new Pricing();
        pricing.setAmount(new java.math.BigDecimal("50.00"));
        pricing.setCurrency("INR");
        hall.setPricing(pricing);
        venue.addHall(hall);

        Venue saved = venueRepository.save(venue);
        Hall savedHall = saved.getHalls().get(0);
        Address savedAddress = saved.getAddress();

        assertThat(saved.getCreatedAt()).isNotNull();
        assertThat(saved.getUpdatedAt()).isNotNull();
        assertThat(saved.getCreatedAt()).isEqualTo(saved.getUpdatedAt());

        assertThat(savedAddress.getCreatedAt()).isNotNull();
        assertThat(savedAddress.getUpdatedAt()).isNotNull();
        assertThat(savedAddress.getCreatedAt()).isEqualTo(savedAddress.getUpdatedAt());

        assertThat(savedHall.getCreatedAt()).isNotNull();
        assertThat(savedHall.getUpdatedAt()).isNotNull();
        assertThat(savedHall.getCreatedAt()).isEqualTo(savedHall.getUpdatedAt());
    }

    @Test
    void updateUser_advancesUpdatedAt_keepsCreatedAt() throws InterruptedException {
        User saved = userRepository.save(newUser("update-ts@example.com"));
        Instant createdAt = saved.getCreatedAt();
        Instant updatedAtOnInsert = saved.getUpdatedAt();

        Thread.sleep(15);

        saved.setFullName("Updated Name");
        User updated = userRepository.save(saved);

        assertThat(updated.getCreatedAt()).isEqualTo(createdAt);
        assertThat(updated.getUpdatedAt()).isAfter(updatedAtOnInsert);
    }

    @Test
    void updateVenue_advancesUpdatedAt_keepsCreatedAt() throws InterruptedException {
        User owner = userRepository.save(newUser("venue-update@example.com"));
        Venue venue = new Venue();
        venue.setName("Before");
        venue.setAddress(address("1 Loc St", "Loc"));
        venue.setOwner(owner);
        Venue saved = venueRepository.save(venue);

        Instant createdAt = saved.getCreatedAt();
        Instant updatedAtOnInsert = saved.getUpdatedAt();

        Thread.sleep(15);

        saved.setName("After");
        Venue updated = venueRepository.save(saved);

        assertThat(updated.getCreatedAt()).isEqualTo(createdAt);
        assertThat(updated.getUpdatedAt()).isAfter(updatedAtOnInsert);
    }

    @Test
    void persistVenue_nullStatus_defaultsToActive_andSetsTimestamps() {
        User owner = userRepository.save(newUser("status-null@example.com"));

        Venue venue = new Venue();
        venue.setName("Null Status");
        venue.setAddress(address("1 Loc St", "Loc"));
        venue.setOwner(owner);
        venue.setStatus(null);

        Venue saved = venueRepository.save(venue);

        assertThat(saved.getStatus()).isEqualTo(VenueStatus.ACTIVE);
        assertThat(saved.getCreatedAt()).isNotNull();
        assertThat(saved.getUpdatedAt()).isNotNull();
        assertThat(saved.getCreatedAt()).isEqualTo(saved.getUpdatedAt());
    }

    @Test
    void persistUser_preservesPreSetTimestamps() {
        Instant created = Instant.parse("2020-01-15T10:15:30Z");
        Instant updated = Instant.parse("2020-02-20T11:00:00Z");

        User user = newUser("preset-ts@example.com");
        user.setCreatedAt(created);
        user.setUpdatedAt(updated);

        User saved = userRepository.save(user);

        assertThat(saved.getCreatedAt()).isEqualTo(created);
        assertThat(saved.getUpdatedAt()).isEqualTo(updated);
    }

    private Address address(String street, String city) {
        Address address = new Address();
        address.setStreet(street);
        address.setCity(city);
        address.setState("TX");
        address.setCountry("US");
        address.setPincode("00000");
        address.setEmail("venue@example.com");
        address.setPhone("555-0100");
        return address;
    }

    private User newUser(String email) {
        User user = new User();
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode("password123"));
        user.setRole(Role.HOST);
        user.setAuthProvider(AuthProvider.LOCAL);
        return user;
    }
}
