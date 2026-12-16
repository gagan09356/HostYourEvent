package com.hostyourevent.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hostyourevent.entity.AuthProvider;
import com.hostyourevent.entity.Role;
import com.hostyourevent.entity.User;
import com.hostyourevent.entity.Venue;
import com.hostyourevent.entity.VenueStatus;
import com.hostyourevent.repository.UserRepository;
import com.hostyourevent.repository.VenueRepository;
import com.hostyourevent.service.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest
@AutoConfigureMockMvc
class VenueControllerTest {

    private static final String CREATE_BODY = """
            {
              "name": "Grand Hall",
              "address": {
                "street": "100 Downtown Ave",
                "city": "Downtown",
                "state": "TX",
                "country": "US",
                "pincode": "78701",
                "email": "grand@example.com",
                "phone": "555-1000"
              },
              "halls": [
                {
                  "name": "Main",
                  "capacity": 100,
                  "activities": ["Wedding", "Conference"],
                  "offerings": ["Catering", "AV"],
                  "pricing": {"amount": 1500.00, "currency": "INR"}
                }
              ]
            }
            """;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private VenueRepository venueRepository;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JsonMapper jsonMapper;

    private User host;
    private User otherHost;
    private User admin;
    private User user;
    private String hostToken;
    private String otherHostToken;
    private String adminToken;
    private String userToken;

    @BeforeEach
    void setUp() {
        venueRepository.deleteAll();
        userRepository.deleteAll();

        host = seedUser("host@example.com", Role.HOST);
        otherHost = seedUser("other-host@example.com", Role.HOST);
        admin = seedUser("admin@example.com", Role.ADMIN);
        user = seedUser("user@example.com", Role.USER);

        hostToken = jwtService.createAccessToken(host);
        otherHostToken = jwtService.createAccessToken(otherHost);
        adminToken = jwtService.createAccessToken(admin);
        userToken = jwtService.createAccessToken(user);
    }

    @Test
    void create_host_returns201WithOwnerActiveAndHalls() throws Exception {
        MvcResult result = mockMvc.perform(post("/venues")
                        .header(HttpHeaders.AUTHORIZATION, bearer(hostToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CREATE_BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Grand Hall"))
                .andExpect(jsonPath("$.address.street").value("100 Downtown Ave"))
                .andExpect(jsonPath("$.address.city").value("Downtown"))
                .andExpect(jsonPath("$.address.state").value("TX"))
                .andExpect(jsonPath("$.address.country").value("US"))
                .andExpect(jsonPath("$.address.pincode").value("78701"))
                .andExpect(jsonPath("$.address.id").isNumber())
                .andExpect(jsonPath("$.ownerId").value(host.getId().intValue()))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.halls.length()").value(1))
                .andExpect(jsonPath("$.halls[0].name").value("Main"))
                .andExpect(jsonPath("$.halls[0].capacity").value(100))
                .andExpect(jsonPath("$.halls[0].activities[0]").value("Wedding"))
                .andExpect(jsonPath("$.halls[0].offerings[0]").value("Catering"))
                .andExpect(jsonPath("$.createdAt").isNotEmpty())
                .andExpect(jsonPath("$.updatedAt").doesNotExist())
                .andReturn();

        JsonNode body = jsonMapper.readTree(result.getResponse().getContentAsByteArray());
        assertThat(body.get("address").get("latitude").isNull()).isTrue();
        assertThat(body.get("address").get("longitude").isNull()).isTrue();
        assertThat(venueRepository.count()).isEqualTo(1);
        Venue persisted = venueRepository.findAll().get(0);
        assertThat(persisted.getAddress()).isNotNull();
        assertThat(persisted.getAddress().getId()).isEqualTo(body.get("address").get("id").asLong());
    }

    @Test
    void create_withCoordinates_echoesLatitudeAndLongitude() throws Exception {
        mockMvc.perform(post("/venues")
                        .header(HttpHeaders.AUTHORIZATION, bearer(hostToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Geo Hall",
                                  "address": {
                                    "street": "500 Map Rd",
                                    "city": "Austin",
                                    "state": "TX",
                                    "country": "US",
                                    "pincode": "78702",
                                    "latitude": 30.2672,
                                    "longitude": -97.7431,
                                    "email": "venue@example.com",
                                    "phone": "555-0100"},
                                  "halls": []
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.address.street").value("500 Map Rd"))
                .andExpect(jsonPath("$.address.city").value("Austin"))
                .andExpect(jsonPath("$.address.state").value("TX"))
                .andExpect(jsonPath("$.address.country").value("US"))
                .andExpect(jsonPath("$.address.pincode").value("78702"))
                .andExpect(jsonPath("$.address.id").isNumber())
                .andExpect(jsonPath("$.address.latitude").value(30.2672))
                .andExpect(jsonPath("$.address.longitude").value(-97.7431));

        assertThat(venueRepository.count()).isEqualTo(1);
        assertThat(venueRepository.findAll().get(0).getAddress()).isNotNull();
    }

    @Test
    void create_emptyHallsList_returns201() throws Exception {
        mockMvc.perform(post("/venues")
                        .header(HttpHeaders.AUTHORIZATION, bearer(hostToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name":"Empty Halls",
                                  "address":{"street":"1 Uptown","city":"Uptown","state":"TX","country":"US","pincode":"00000","email":"venue@example.com","phone":"555-0100"},
                                  "halls":[]
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.halls.length()").value(0))
                .andExpect(jsonPath("$.status").value("ACTIVE"));
    }

    @Test
    void list_returnsPageMetadata() throws Exception {
        createVenueAs(hostToken, "Alpha", "City A");
        createVenueAs(hostToken, "Beta", "City B");

        mockMvc.perform(get("/venues")
                        .param("page", "0")
                        .param("size", "1")
                        .header(HttpHeaders.AUTHORIZATION, bearer(hostToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.size").value(1))
                .andExpect(jsonPath("$.number").value(0));
    }

    @Test
    void list_defaultsToPageZero() throws Exception {
        createVenueAs(hostToken, "Solo", "Here");

        mockMvc.perform(get("/venues")
                        .header(HttpHeaders.AUTHORIZATION, bearer(hostToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.number").value(0))
                .andExpect(jsonPath("$.size").value(20));
    }

    @Test
    void list_pageSizeOver100_clampedTo100() throws Exception {
        createVenueAs(hostToken, "Sized", "Here");

        mockMvc.perform(get("/venues")
                        .param("size", "250")
                        .header(HttpHeaders.AUTHORIZATION, bearer(hostToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(100));
    }

    @Test
    void list_filterByName() throws Exception {
        createVenueAs(hostToken, "Sunset Pavilion", "North");
        createVenueAs(hostToken, "Moon Hall", "North");

        mockMvc.perform(get("/venues")
                        .param("name", "sunset")
                        .header(HttpHeaders.AUTHORIZATION, bearer(hostToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].name").value("Sunset Pavilion"));
    }

    @Test
    void list_filterByCity() throws Exception {
        createVenueAs(hostToken, "One", "Austin TX");
        createVenueAs(hostToken, "Two", "Dallas TX");

        mockMvc.perform(get("/venues")
                        .param("city", "austin")
                        .header(HttpHeaders.AUTHORIZATION, bearer(hostToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].address.city").value("Austin TX"));
    }

    @Test
    void list_filterByNameAndCity_andLogic() throws Exception {
        createVenueAs(hostToken, "Garden Venue", "Austin");
        createVenueAs(hostToken, "Garden Venue", "Dallas");
        createVenueAs(hostToken, "Rooftop", "Austin");

        mockMvc.perform(get("/venues")
                        .param("name", "Garden")
                        .param("city", "Austin")
                        .header(HttpHeaders.AUTHORIZATION, bearer(hostToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].name").value("Garden Venue"))
                .andExpect(jsonPath("$.content[0].address.city").value("Austin"));
    }

    @Test
    void list_blankFiltersIgnored() throws Exception {
        createVenueAs(hostToken, "Keep", "Here");

        mockMvc.perform(get("/venues")
                        .param("name", "   ")
                        .param("city", "")
                        .header(HttpHeaders.AUTHORIZATION, bearer(hostToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void list_hostSeesOnlyOwnVenues() throws Exception {
        createVenueAs(hostToken, "Mine", "A");
        createVenueAs(otherHostToken, "Theirs", "B");

        mockMvc.perform(get("/venues")
                        .header(HttpHeaders.AUTHORIZATION, bearer(hostToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].name").value("Mine"))
                .andExpect(jsonPath("$.content[0].ownerId").value(host.getId().intValue()));
    }

    @Test
    void list_adminSeesAllOwners() throws Exception {
        createVenueAs(hostToken, "Host Venue", "A");
        createVenueAs(otherHostToken, "Other Venue", "B");

        mockMvc.perform(get("/venues")
                        .header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));
    }

    @Test
    void get_ownVenue_returns200WithHalls() throws Exception {
        Long id = createVenueAs(hostToken, "Owned", "Loc");

        mockMvc.perform(get("/venues/" + id)
                        .header(HttpHeaders.AUTHORIZATION, bearer(hostToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id.intValue()))
                .andExpect(jsonPath("$.halls.length()").value(1));
    }

    @Test
    void get_otherHostOwner_returns403() throws Exception {
        Long id = createVenueAs(hostToken, "Private", "Loc");

        mockMvc.perform(get("/venues/" + id)
                        .header(HttpHeaders.AUTHORIZATION, bearer(otherHostToken)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    void get_missing_returns404() throws Exception {
        mockMvc.perform(get("/venues/999999")
                        .header(HttpHeaders.AUTHORIZATION, bearer(hostToken)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void put_otherHost_returns403() throws Exception {
        Long id = createVenueAs(hostToken, "Locked", "Loc");

        mockMvc.perform(put("/venues/" + id)
                        .header(HttpHeaders.AUTHORIZATION, bearer(otherHostToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name":"Hijack",
                                  "address":{"street":"9 Else","city":"Elsewhere","state":"TX","country":"US","pincode":"00000","email":"venue@example.com","phone":"555-0100"},
                                  "halls":[]
                                }
                                """))
                .andExpect(status().isForbidden());
    }

    @Test
    void put_missing_returns404() throws Exception {
        mockMvc.perform(put("/venues/999999")
                        .header(HttpHeaders.AUTHORIZATION, bearer(hostToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name":"Nope",
                                  "address":{"street":"9 Nowhere","city":"Nowhere","state":"TX","country":"US","pincode":"00000","email":"venue@example.com","phone":"555-0100"},
                                  "halls":[]
                                }
                                """))
                .andExpect(status().isNotFound());
    }

    @Test
    void put_replacesHallsWithoutChangingOwnerOrStatus() throws Exception {
        Long id = createVenueAs(hostToken, "Original", "Old Loc");
        Venue before = venueRepository.findById(id).orElseThrow();
        before.setStatus(VenueStatus.INACTIVE);
        venueRepository.save(before);
        Long addressId = before.getAddress().getId();

        mockMvc.perform(put("/venues/" + id)
                        .header(HttpHeaders.AUTHORIZATION, bearer(hostToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Updated",
                                  "address": {
                                    "street": "200 New St",
                                    "city": "New Loc",
                                    "state": "TX",
                                    "country": "US",
                                    "pincode": "11111","email":"venue@example.com","phone":"555-0100"
                                  },
                                  "halls": [
                                    {
                                      "name": "Replacement",
                                      "capacity": 50,
                                      "activities": ["Party"],
                                      "offerings": ["Bar"],
                                      "pricing": {"amount": 100.00, "currency": "INR"}
                                    }
                                  ]
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Updated"))
                .andExpect(jsonPath("$.address.city").value("New Loc"))
                .andExpect(jsonPath("$.address.street").value("200 New St"))
                .andExpect(jsonPath("$.address.state").value("TX"))
                .andExpect(jsonPath("$.address.country").value("US"))
                .andExpect(jsonPath("$.address.pincode").value("11111"))
                .andExpect(jsonPath("$.address.id").value(addressId.intValue()))
                .andExpect(jsonPath("$.ownerId").value(host.getId().intValue()))
                .andExpect(jsonPath("$.status").value("INACTIVE"))
                .andExpect(jsonPath("$.halls.length()").value(1))
                .andExpect(jsonPath("$.halls[0].name").value("Replacement"))
                .andExpect(jsonPath("$.halls[0].capacity").value(50));

        Venue after = venueRepository.findById(id).orElseThrow();
        assertThat(after.getAddress().getId()).isEqualTo(addressId);
    }

    @Test
    void put_updatesCoordinatesInPlace() throws Exception {
        Long id = createVenueAs(hostToken, "Coords", "Austin");
        Long addressId = venueRepository.findById(id).orElseThrow().getAddress().getId();

        mockMvc.perform(put("/venues/" + id)
                        .header(HttpHeaders.AUTHORIZATION, bearer(hostToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Coords",
                                  "address": {
                                    "street": "1 Main St",
                                    "city": "Austin",
                                    "state": "TX",
                                    "country": "US",
                                    "pincode": "00000",
                                    "latitude": 30.25,
                                    "longitude": -97.75,
                                    "email": "venue@example.com",
                                    "phone": "555-0100"},
                                  "halls": []
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.address.id").value(addressId.intValue()))
                .andExpect(jsonPath("$.address.latitude").value(30.25))
                .andExpect(jsonPath("$.address.longitude").value(-97.75));
    }

    @Test
    void put_emptyHallsList_clearsHalls() throws Exception {
        Long id = createVenueAs(hostToken, "Has Halls", "Loc");

        mockMvc.perform(put("/venues/" + id)
                        .header(HttpHeaders.AUTHORIZATION, bearer(hostToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name":"Has Halls",
                                  "address":{"street":"1 Loc St","city":"Loc","state":"TX","country":"US","pincode":"00000","email":"venue@example.com","phone":"555-0100"},
                                  "halls":[]
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.halls.length()").value(0));
    }

    @Test
    void patch_statusActiveToInactiveAndBack() throws Exception {
        Long id = createVenueAs(hostToken, "Toggle", "Loc");

        mockMvc.perform(patch("/venues/" + id + "/status")
                        .header(HttpHeaders.AUTHORIZATION, bearer(hostToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"INACTIVE"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("INACTIVE"));

        mockMvc.perform(patch("/venues/" + id + "/status")
                        .header(HttpHeaders.AUTHORIZATION, bearer(hostToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"ACTIVE"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"));
    }

    @Test
    void patch_otherHost_returns403() throws Exception {
        Long id = createVenueAs(hostToken, "Status Locked", "Loc");

        mockMvc.perform(patch("/venues/" + id + "/status")
                        .header(HttpHeaders.AUTHORIZATION, bearer(otherHostToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"INACTIVE"}
                                """))
                .andExpect(status().isForbidden());
    }

    @Test
    void delete_softSetsInactive_andIsIdempotent() throws Exception {
        Long id = createVenueAs(hostToken, "Soft", "Loc");
        Long addressId = venueRepository.findById(id).orElseThrow().getAddress().getId();

        mockMvc.perform(delete("/venues/" + id)
                        .header(HttpHeaders.AUTHORIZATION, bearer(hostToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("INACTIVE"))
                .andExpect(jsonPath("$.address.id").value(addressId.intValue()))
                .andExpect(jsonPath("$.address.street").value("1 Main St"))
                .andExpect(jsonPath("$.address.city").value("Loc"))
                .andExpect(jsonPath("$.address.state").value("TX"))
                .andExpect(jsonPath("$.address.country").value("US"))
                .andExpect(jsonPath("$.address.pincode").value("00000"));

        mockMvc.perform(delete("/venues/" + id)
                        .header(HttpHeaders.AUTHORIZATION, bearer(hostToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("INACTIVE"))
                .andExpect(jsonPath("$.address.id").value(addressId.intValue()))
                .andExpect(jsonPath("$.address.street").value("1 Main St"))
                .andExpect(jsonPath("$.address.city").value("Loc"));

        Venue after = venueRepository.findById(id).orElseThrow();
        assertThat(after.getStatus()).isEqualTo(VenueStatus.INACTIVE);
        assertThat(after.getAddress()).isNotNull();
        assertThat(after.getAddress().getId()).isEqualTo(addressId);
    }

    @Test
    void delete_otherHost_returns403() throws Exception {
        Long id = createVenueAs(hostToken, "No Delete", "Loc");

        mockMvc.perform(delete("/venues/" + id)
                        .header(HttpHeaders.AUTHORIZATION, bearer(otherHostToken)))
                .andExpect(status().isForbidden());
    }

    @Test
    void delete_missing_returns404() throws Exception {
        mockMvc.perform(delete("/venues/999999")
                        .header(HttpHeaders.AUTHORIZATION, bearer(hostToken)))
                .andExpect(status().isNotFound());
    }

    @Test
    void userRole_returns403Json() throws Exception {
        mockMvc.perform(get("/venues")
                        .header(HttpHeaders.AUTHORIZATION, bearer(userToken)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.error").value("Forbidden"))
                .andExpect(jsonPath("$.message").value("Access denied"));
    }

    @Test
    void unauthenticated_returns401() throws Exception {
        mockMvc.perform(get("/venues"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void create_blankName_returns400() throws Exception {
        mockMvc.perform(post("/venues")
                        .header(HttpHeaders.AUTHORIZATION, bearer(hostToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name":"  ",
                                  "address":{"street":"1 Downtown","city":"Downtown","state":"TX","country":"US","pincode":"00000","email":"venue@example.com","phone":"555-0100"},
                                  "halls":[]
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void create_missingAddress_returns400() throws Exception {
        mockMvc.perform(post("/venues")
                        .header(HttpHeaders.AUTHORIZATION, bearer(hostToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name":"Named",
                                  "halls":[]
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void create_blankStreet_returns400() throws Exception {
        mockMvc.perform(post("/venues")
                        .header(HttpHeaders.AUTHORIZATION, bearer(hostToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name":"Named",
                                  "address":{"street":"","city":"Downtown","state":"TX","country":"US","pincode":"00000","email":"venue@example.com","phone":"555-0100"},
                                  "halls":[]
                                }
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void create_blankCity_returns400() throws Exception {
        mockMvc.perform(post("/venues")
                        .header(HttpHeaders.AUTHORIZATION, bearer(hostToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name":"Named",
                                  "address":{"street":"1 St","city":"  ","state":"TX","country":"US","pincode":"00000","email":"venue@example.com","phone":"555-0100"},
                                  "halls":[]
                                }
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void create_blankState_returns400() throws Exception {
        mockMvc.perform(post("/venues")
                        .header(HttpHeaders.AUTHORIZATION, bearer(hostToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name":"Named",
                                  "address":{"street":"1 St","city":"Downtown","state":"","country":"US","pincode":"00000","email":"venue@example.com","phone":"555-0100"},
                                  "halls":[]
                                }
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void create_blankCountry_returns400() throws Exception {
        mockMvc.perform(post("/venues")
                        .header(HttpHeaders.AUTHORIZATION, bearer(hostToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name":"Named",
                                  "address":{"street":"1 St","city":"Downtown","state":"TX","country":"","pincode":"00000","email":"venue@example.com","phone":"555-0100"},
                                  "halls":[]
                                }
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void create_blankPincode_returns400() throws Exception {
        mockMvc.perform(post("/venues")
                        .header(HttpHeaders.AUTHORIZATION, bearer(hostToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name":"Named",
                                  "address":{"street":"1 St","city":"Downtown","state":"TX","country":"US","pincode":"   ","email":"venue@example.com","phone":"555-0100"},
                                  "halls":[]
                                }
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void create_blankEmail_returns400() throws Exception {
        mockMvc.perform(post("/venues")
                        .header(HttpHeaders.AUTHORIZATION, bearer(hostToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name":"Named",
                                  "address":{"street":"1 St","city":"Downtown","state":"TX","country":"US","pincode":"00000","email":"  ","phone":"555-0100"},
                                  "halls":[]
                                }
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void create_invalidEmail_returns400() throws Exception {
        mockMvc.perform(post("/venues")
                        .header(HttpHeaders.AUTHORIZATION, bearer(hostToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name":"Named",
                                  "address":{"street":"1 St","city":"Downtown","state":"TX","country":"US","pincode":"00000","email":"not-an-email","phone":"555-0100"},
                                  "halls":[]
                                }
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void create_blankPhone_returns400() throws Exception {
        mockMvc.perform(post("/venues")
                        .header(HttpHeaders.AUTHORIZATION, bearer(hostToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name":"Named",
                                  "address":{"street":"1 St","city":"Downtown","state":"TX","country":"US","pincode":"00000","email":"venue@example.com","phone":""},
                                  "halls":[]
                                }
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void putHallPricing_ownerUpdates_otherHostForbidden_nonInrRejected() throws Exception {
        Long venueId = createVenueAs(hostToken, "Priced", "Austin");
        MvcResult getResult = mockMvc.perform(get("/venues/" + venueId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(hostToken)))
                .andExpect(status().isOk())
                .andReturn();
        Long hallId = jsonMapper
                .readTree(getResult.getResponse().getContentAsByteArray())
                .get("halls")
                .get(0)
                .get("id")
                .asLong();

        mockMvc.perform(put("/venues/" + venueId + "/halls/" + hallId + "/pricing")
                        .header(HttpHeaders.AUTHORIZATION, bearer(otherHostToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"amount":250.00,"currency":"INR"}
                                """))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/venues/" + venueId + "/halls/" + hallId + "/pricing")
                        .header(HttpHeaders.AUTHORIZATION, bearer(hostToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"amount":250.00,"currency":"USD"}
                                """))
                .andExpect(status().isBadRequest());

        mockMvc.perform(put("/venues/" + venueId + "/halls/" + hallId + "/pricing")
                        .header(HttpHeaders.AUTHORIZATION, bearer(hostToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"amount":250.00,"currency":"INR"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.amount").value(250.0))
                .andExpect(jsonPath("$.currency").value("INR"));
    }

    @Test
    void put_nullAddress_returns400() throws Exception {
        Long id = createVenueAs(hostToken, "Has Address", "Loc");

        mockMvc.perform(put("/venues/" + id)
                        .header(HttpHeaders.AUTHORIZATION, bearer(hostToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name":"Has Address",
                                  "halls":[]
                                }
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void create_capacityLessThanOne_returns400() throws Exception {
        mockMvc.perform(post("/venues")
                        .header(HttpHeaders.AUTHORIZATION, bearer(hostToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Bad Cap",
                                  "address":{"street":"1 Here","city":"Here","state":"TX","country":"US","pincode":"00000","email":"venue@example.com","phone":"555-0100"},
                                  "halls": [{"name":"H","capacity":0,"activities":[],"offerings":[],"pricing":{"amount":100.00,"currency":"INR"}}]
                                }
                                """))
                .andExpect(status().isBadRequest());
    }

    private Long createVenueAs(String token, String name, String city) throws Exception {
        MvcResult result = mockMvc.perform(post("/venues")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "%s",
                                  "address": {
                                    "street": "1 Main St",
                                    "city": "%s",
                                    "state": "TX",
                                    "country": "US",
                                    "pincode": "00000","email":"venue@example.com","phone":"555-0100"
                                  },
                                  "halls": [
                                    {
                                      "name": "Main",
                                      "capacity": 100,
                                      "activities": ["Wedding"],
                                      "offerings": ["Catering"],
                                      "pricing": {"amount": 100.00, "currency": "INR"}
                                    }
                                  ]
                                }
                                """.formatted(name, city)))
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode body = jsonMapper.readTree(result.getResponse().getContentAsByteArray());
        return body.get("id").asLong();
    }

    private User seedUser(String email, Role role) {
        User seeded = new User();
        seeded.setEmail(email);
        seeded.setPasswordHash(passwordEncoder.encode("password123"));
        seeded.setRole(role);
        seeded.setAuthProvider(AuthProvider.LOCAL);
        return userRepository.save(seeded);
    }

    private static String bearer(String token) {
        return "Bearer " + token;
    }
}
