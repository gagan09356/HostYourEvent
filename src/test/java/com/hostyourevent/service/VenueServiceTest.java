package com.hostyourevent.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hostyourevent.config.UserPrincipal;
import com.hostyourevent.dtos.AddressRequest;
import com.hostyourevent.dtos.CreateVenueRequest;
import com.hostyourevent.dtos.HallRequest;
import com.hostyourevent.dtos.PricingRequest;
import com.hostyourevent.dtos.UpdateVenueRequest;
import com.hostyourevent.dtos.UpdateVenueStatusRequest;
import com.hostyourevent.dtos.VenueResponse;
import com.hostyourevent.entity.AuthProvider;
import com.hostyourevent.entity.Role;
import com.hostyourevent.entity.User;
import com.hostyourevent.entity.VenueStatus;
import com.hostyourevent.exceptions.ApiException;
import com.hostyourevent.repository.UserRepository;
import com.hostyourevent.repository.VenueRepository;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;

@SpringBootTest
class VenueServiceTest {

    @Autowired
    private VenueService venueService;

    @Autowired
    private VenueRepository venueRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private User host;
    private User otherHost;
    private User admin;
    private UserPrincipal hostPrincipal;
    private UserPrincipal otherHostPrincipal;
    private UserPrincipal adminPrincipal;

    @BeforeEach
    void setUp() {
        venueRepository.deleteAll();
        userRepository.deleteAll();

        host = seedUser("svc-host@example.com", Role.HOST);
        otherHost = seedUser("svc-other@example.com", Role.HOST);
        admin = seedUser("svc-admin@example.com", Role.ADMIN);

        hostPrincipal = principal(host);
        otherHostPrincipal = principal(otherHost);
        adminPrincipal = principal(admin);
    }

    @Test
    void create_persistsHallsActivitiesAndOfferings_underOpenInViewFalse() {
        VenueResponse created = venueService.create(hostPrincipal, createRequest(
                "Open View Venue",
                "Center",
                List.of(hall("Ballroom", 200, List.of("Gala", "Concert"), List.of("Stage", "Lights")))));

        assertThat(created.getOwnerId()).isEqualTo(host.getId());
        assertThat(created.getStatus()).isEqualTo(VenueStatus.ACTIVE);
        assertThat(created.getAddress().getId()).isNotNull();
        assertThat(created.getAddress().getCity()).isEqualTo("Center");
        assertThat(created.getAddress().getStreet()).isEqualTo("1 Main St");
        assertThat(created.getAddress().getState()).isEqualTo("TX");
        assertThat(created.getAddress().getCountry()).isEqualTo("US");
        assertThat(created.getAddress().getPincode()).isEqualTo("00000");
        assertThat(created.getAddress().getLatitude()).isNull();
        assertThat(created.getAddress().getLongitude()).isNull();
        assertThat(created.getHalls()).hasSize(1);
        assertThat(created.getHalls().get(0).getActivities()).containsExactly("Gala", "Concert");
        assertThat(created.getHalls().get(0).getOfferings()).containsExactly("Stage", "Lights");

        VenueResponse fetched = venueService.get(hostPrincipal, created.getId());
        assertThat(fetched.getHalls()).hasSize(1);
        assertThat(fetched.getHalls().get(0).getName()).isEqualTo("Ballroom");
        assertThat(fetched.getHalls().get(0).getCapacity()).isEqualTo(200);
        assertThat(fetched.getAddress().getId()).isEqualTo(created.getAddress().getId());
        assertThat(fetched.getAddress().getLatitude()).isNull();
        assertThat(fetched.getAddress().getLongitude()).isNull();
    }

    @Test
    void create_withCoordinates_persistsAndEchoes() {
        CreateVenueRequest request = createRequest("Geo Venue", "Austin", List.of());
        request.getAddress().setLatitude(30.2672);
        request.getAddress().setLongitude(-97.7431);

        VenueResponse created = venueService.create(hostPrincipal, request);

        assertThat(created.getAddress().getLatitude()).isEqualTo(30.2672);
        assertThat(created.getAddress().getLongitude()).isEqualTo(-97.7431);

        VenueResponse fetched = venueService.get(hostPrincipal, created.getId());
        assertThat(fetched.getAddress().getId()).isEqualTo(created.getAddress().getId());
        assertThat(fetched.getAddress().getLatitude()).isEqualTo(30.2672);
        assertThat(fetched.getAddress().getLongitude()).isEqualTo(-97.7431);
    }

    @Test
    void create_emptyHalls_ok() {
        VenueResponse created = venueService.create(hostPrincipal, createRequest("No Halls", "East", List.of()));

        assertThat(created.getHalls()).isEmpty();
        assertThat(venueService.get(hostPrincipal, created.getId()).getHalls()).isEmpty();
    }

    @Test
    void list_hostScoped_adminSeesAll() {
        venueService.create(hostPrincipal, createRequest("Host One", "A", List.of()));
        venueService.create(otherHostPrincipal, createRequest("Host Two", "B", List.of()));

        Page<VenueResponse> hostPage = venueService.list(hostPrincipal, null, null, PageRequest.of(0, 20));
        Page<VenueResponse> adminPage = venueService.list(adminPrincipal, null, null, PageRequest.of(0, 20));

        assertThat(hostPage.getTotalElements()).isEqualTo(1);
        assertThat(hostPage.getContent().get(0).getOwnerId()).isEqualTo(host.getId());
        assertThat(adminPage.getTotalElements()).isEqualTo(2);
    }

    @Test
    void list_filtersAndBlankIgnored() {
        venueService.create(hostPrincipal, createRequest("River Hall", "Austin", List.of()));
        venueService.create(hostPrincipal, createRequest("River Hall", "Dallas", List.of()));
        venueService.create(hostPrincipal, createRequest("Lake House", "Austin", List.of()));

        assertThat(venueService.list(hostPrincipal, "River", null, PageRequest.of(0, 20)).getTotalElements())
                .isEqualTo(2);
        assertThat(venueService.list(hostPrincipal, null, "Austin", PageRequest.of(0, 20)).getTotalElements())
                .isEqualTo(2);
        assertThat(venueService.list(hostPrincipal, "River", "Austin", PageRequest.of(0, 20)).getTotalElements())
                .isEqualTo(1);
        assertThat(venueService.list(hostPrincipal, "  ", "", PageRequest.of(0, 20)).getTotalElements())
                .isEqualTo(3);
    }

    @Test
    void list_pageSizeOver100_clamped() {
        venueService.create(hostPrincipal, createRequest("Paged", "Here", List.of()));

        Page<VenueResponse> page = venueService.list(hostPrincipal, null, null, PageRequest.of(0, 250));

        assertThat(page.getSize()).isEqualTo(100);
        assertThat(page.getNumber()).isEqualTo(0);
        assertThat(page.getTotalElements()).isEqualTo(1);
    }

    @Test
    void get_otherHost_forbidden_missing_notFound() {
        VenueResponse created = venueService.create(hostPrincipal, createRequest("Secret", "Loc", List.of()));

        assertThatThrownBy(() -> venueService.get(otherHostPrincipal, created.getId()))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));

        assertThatThrownBy(() -> venueService.get(hostPrincipal, 999_999L))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.NOT_FOUND));
    }

    @Test
    void update_replacesHalls_keepsOwnerAndStatus() throws InterruptedException {
        VenueResponse created = venueService.create(
                hostPrincipal,
                createRequest("Old", "Old Loc", List.of(hall("Old Hall", 10, List.of("A"), List.of("O")))));

        var before = venueRepository.findById(created.getId()).orElseThrow();
        Instant createdAt = before.getCreatedAt();
        Instant updatedAtBefore = before.getUpdatedAt();
        Long addressId = before.getAddress().getId();

        UpdateVenueStatusRequest inactive = new UpdateVenueStatusRequest();
        inactive.setStatus(VenueStatus.INACTIVE);
        venueService.updateStatus(hostPrincipal, created.getId(), inactive);

        Thread.sleep(15);

        UpdateVenueRequest update = new UpdateVenueRequest();
        update.setName("New");
        update.setAddress(addressRequest("2 New St", "New Loc"));
        update.setHalls(List.of(hall("New Hall", 40, List.of("B"), List.of("P"))));

        VenueResponse updated = venueService.update(hostPrincipal, created.getId(), update);

        assertThat(updated.getName()).isEqualTo("New");
        assertThat(updated.getAddress().getCity()).isEqualTo("New Loc");
        assertThat(updated.getAddress().getStreet()).isEqualTo("2 New St");
        assertThat(updated.getAddress().getState()).isEqualTo("TX");
        assertThat(updated.getAddress().getCountry()).isEqualTo("US");
        assertThat(updated.getAddress().getPincode()).isEqualTo("00000");
        assertThat(updated.getAddress().getId()).isEqualTo(addressId);
        assertThat(updated.getOwnerId()).isEqualTo(host.getId());
        assertThat(updated.getStatus()).isEqualTo(VenueStatus.INACTIVE);
        assertThat(updated.getHalls()).hasSize(1);
        assertThat(updated.getHalls().get(0).getName()).isEqualTo("New Hall");
        assertThat(updated.getHalls().get(0).getCapacity()).isEqualTo(40);
        assertThat(updated.getCreatedAt()).isEqualTo(created.getCreatedAt());

        var after = venueRepository.findById(created.getId()).orElseThrow();
        assertThat(after.getCreatedAt()).isEqualTo(createdAt);
        assertThat(after.getUpdatedAt()).isAfter(updatedAtBefore);
        assertThat(after.getAddress().getId()).isEqualTo(addressId);
    }

    @Test
    void update_mutatesCoordinatesInPlace() {
        CreateVenueRequest create = createRequest("Coord Venue", "Austin", List.of());
        create.getAddress().setLatitude(10.0);
        create.getAddress().setLongitude(20.0);
        VenueResponse created = venueService.create(hostPrincipal, create);
        Long addressId = created.getAddress().getId();

        UpdateVenueRequest update = new UpdateVenueRequest();
        update.setName("Coord Venue");
        AddressRequest next = addressRequest("1 Main St", "Austin");
        next.setLatitude(30.25);
        next.setLongitude(-97.75);
        update.setAddress(next);
        update.setHalls(List.of());

        VenueResponse updated = venueService.update(hostPrincipal, created.getId(), update);

        assertThat(updated.getAddress().getId()).isEqualTo(addressId);
        assertThat(updated.getAddress().getLatitude()).isEqualTo(30.25);
        assertThat(updated.getAddress().getLongitude()).isEqualTo(-97.75);
    }

    @Test
    void update_emptyHalls_clearsExisting() {
        VenueResponse created = venueService.create(
                hostPrincipal,
                createRequest("Clear", "Loc", List.of(hall("Temp", 5, List.of(), List.of()))));

        UpdateVenueRequest update = new UpdateVenueRequest();
        update.setName("Clear");
        update.setAddress(addressRequest("1 Main St", "Loc"));
        update.setHalls(List.of());

        assertThat(venueService.update(hostPrincipal, created.getId(), update).getHalls()).isEmpty();
    }

    @Test
    void softDelete_setsInactive_andIsIdempotent() {
        VenueResponse created = venueService.create(hostPrincipal, createRequest("Soft", "Loc", List.of()));
        Long addressId = created.getAddress().getId();

        VenueResponse first = venueService.softDelete(hostPrincipal, created.getId());
        VenueResponse second = venueService.softDelete(hostPrincipal, created.getId());

        assertThat(first.getStatus()).isEqualTo(VenueStatus.INACTIVE);
        assertThat(first.getAddress().getId()).isEqualTo(addressId);
        assertThat(first.getAddress().getStreet()).isEqualTo("1 Main St");
        assertThat(first.getAddress().getCity()).isEqualTo("Loc");
        assertThat(second.getStatus()).isEqualTo(VenueStatus.INACTIVE);
        assertThat(second.getAddress().getId()).isEqualTo(addressId);

        var persisted = venueRepository.findById(created.getId()).orElseThrow();
        assertThat(persisted.getStatus()).isEqualTo(VenueStatus.INACTIVE);
        assertThat(persisted.getAddress()).isNotNull();
        assertThat(persisted.getAddress().getId()).isEqualTo(addressId);

        VenueResponse stillPresent = venueService.get(hostPrincipal, created.getId());
        assertThat(stillPresent.getAddress().getId()).isEqualTo(addressId);
        assertThat(stillPresent.getAddress().getStreet()).isEqualTo("1 Main St");
        assertThat(stillPresent.getAddress().getCity()).isEqualTo("Loc");
    }

    @Test
    void softDelete_alreadyInactive_staysInactive() {
        VenueResponse created = venueService.create(hostPrincipal, createRequest("Already", "Loc", List.of()));
        UpdateVenueStatusRequest inactive = new UpdateVenueStatusRequest();
        inactive.setStatus(VenueStatus.INACTIVE);
        venueService.updateStatus(hostPrincipal, created.getId(), inactive);

        VenueResponse deleted = venueService.softDelete(hostPrincipal, created.getId());

        assertThat(deleted.getStatus()).isEqualTo(VenueStatus.INACTIVE);
    }

    @Test
    void userRolePrincipal_deniedAtService() {
        User regular = seedUser("svc-user@example.com", Role.USER);
        UserPrincipal userPrincipal = principal(regular);

        assertThatThrownBy(() -> venueService.create(userPrincipal, createRequest("Nope", "Loc", List.of())))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
    }

    private CreateVenueRequest createRequest(String name, String city, List<HallRequest> halls) {
        CreateVenueRequest request = new CreateVenueRequest();
        request.setName(name);
        request.setAddress(addressRequest("1 Main St", city));
        request.setHalls(halls);
        return request;
    }

    private AddressRequest addressRequest(String street, String city) {
        AddressRequest address = new AddressRequest();
        address.setStreet(street);
        address.setCity(city);
        address.setState("TX");
        address.setCountry("US");
        address.setPincode("00000");
        address.setEmail("venue@example.com");
        address.setPhone("555-0100");
        return address;
    }

    private HallRequest hall(String name, int capacity, List<String> activities, List<String> offerings) {
        HallRequest hall = new HallRequest();
        hall.setName(name);
        hall.setCapacity(capacity);
        hall.setActivities(activities);
        hall.setOfferings(offerings);
        PricingRequest pricing = new PricingRequest();
        pricing.setAmount(new java.math.BigDecimal("100.00"));
        pricing.setCurrency("INR");
        hall.setPricing(pricing);
        return hall;
    }

    private User seedUser(String email, Role role) {
        User seeded = new User();
        seeded.setEmail(email);
        seeded.setPasswordHash(passwordEncoder.encode("password123"));
        seeded.setRole(role);
        seeded.setAuthProvider(AuthProvider.LOCAL);
        return userRepository.save(seeded);
    }

    private static UserPrincipal principal(User user) {
        return new UserPrincipal(user.getId(), user.getEmail(), user.getRole());
    }
}
