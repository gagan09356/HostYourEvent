package com.hostyourevent.service;

import com.hostyourevent.config.UserPrincipal;
import com.hostyourevent.dtos.AddressRequest;
import com.hostyourevent.dtos.AddressResponse;
import com.hostyourevent.dtos.CreateVenueRequest;
import com.hostyourevent.dtos.HallRequest;
import com.hostyourevent.dtos.HallResponse;
import com.hostyourevent.dtos.PricingRequest;
import com.hostyourevent.dtos.PricingResponse;
import com.hostyourevent.dtos.UpdateVenueRequest;
import com.hostyourevent.dtos.UpdateVenueStatusRequest;
import com.hostyourevent.dtos.VenueResponse;
import com.hostyourevent.entity.Address;
import com.hostyourevent.entity.Hall;
import com.hostyourevent.entity.Pricing;
import com.hostyourevent.entity.Role;
import com.hostyourevent.entity.User;
import com.hostyourevent.entity.Venue;
import com.hostyourevent.entity.VenueStatus;
import com.hostyourevent.exceptions.ApiException;
import com.hostyourevent.repository.HallRepository;
import com.hostyourevent.repository.UserRepository;
import com.hostyourevent.repository.VenueRepository;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class VenueService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final String DEFAULT_CURRENCY = "INR";

    private final VenueRepository venueRepository;
    private final UserRepository userRepository;
    private final HallRepository hallRepository;

    public VenueService(
            VenueRepository venueRepository, UserRepository userRepository, HallRepository hallRepository) {
        this.venueRepository = venueRepository;
        this.userRepository = userRepository;
        this.hallRepository = hallRepository;
    }

    @Transactional
    public VenueResponse create(UserPrincipal principal, CreateVenueRequest request) {
        requireHostOrAdmin(principal);
        User owner = userRepository.findById(principal.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "User not found"));

        Venue venue = new Venue();
        venue.setName(request.getName().trim());
        venue.setAddress(mapAddress(request.getAddress()));
        venue.setOwner(owner);
        venue.setStatus(VenueStatus.ACTIVE);
        replaceHalls(venue, request.getHalls());

        Venue saved = venueRepository.save(venue);
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public Page<VenueResponse> list(UserPrincipal principal, String name, String city, Pageable pageable) {
        requireHostOrAdmin(principal);
        Long ownerId = principal.getRole() == Role.HOST ? principal.getId() : null;
        Pageable safePageable = sanitizePageable(pageable);
        Page<Venue> page = venueRepository.findFiltered(
                ownerId,
                blankToNull(name),
                blankToNull(city),
                safePageable);
        return page.map(this::toResponse);
    }

    @Transactional(readOnly = true)
    public VenueResponse get(UserPrincipal principal, Long id) {
        requireHostOrAdmin(principal);
        Venue venue = loadAccessibleVenue(principal, id);
        return toResponse(venue);
    }

    @Transactional
    public VenueResponse update(UserPrincipal principal, Long id, UpdateVenueRequest request) {
        requireHostOrAdmin(principal);
        Venue venue = loadAccessibleVenue(principal, id);
        venue.setName(request.getName().trim());
        applyAddress(venue.getAddress(), request.getAddress());
        replaceHalls(venue, request.getHalls());
        return toResponse(venue);
    }

    @Transactional
    public VenueResponse updateStatus(UserPrincipal principal, Long id, UpdateVenueStatusRequest request) {
        requireHostOrAdmin(principal);
        Venue venue = loadAccessibleVenue(principal, id);
        venue.setStatus(request.getStatus());
        return toResponse(venue);
    }

    @Transactional
    public VenueResponse softDelete(UserPrincipal principal, Long id) {
        requireHostOrAdmin(principal);
        Venue venue = loadAccessibleVenue(principal, id);
        venue.setStatus(VenueStatus.INACTIVE);
        return toResponse(venue);
    }

    @Transactional
    public PricingResponse updateHallPricing(
            UserPrincipal principal, Long venueId, Long hallId, PricingRequest request) {
        requireHostOrAdmin(principal);
        Venue venue = loadAccessibleVenue(principal, venueId);
        Hall hall = hallRepository
                .findByIdAndVenueIdWithPricing(hallId, venue.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Hall not found"));

        String currency = normalizeCurrency(request.getCurrency());
        Pricing pricing = hall.getPricing();
        if (pricing == null) {
            pricing = new Pricing();
            hall.setPricing(pricing);
        }
        pricing.setAmount(request.getAmount());
        pricing.setCurrency(currency);
        return toPricingResponse(pricing);
    }

    private Venue loadAccessibleVenue(UserPrincipal principal, Long id) {
        Venue venue = venueRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Venue not found"));
        assertCanAccess(principal, venue);
        return venue;
    }

    private void assertCanAccess(UserPrincipal principal, Venue venue) {
        if (principal.getRole() == Role.ADMIN) {
            return;
        }
        if (principal.getRole() == Role.HOST
                && venue.getOwner() != null
                && principal.getId().equals(venue.getOwner().getId())) {
            return;
        }
        throw new ApiException(HttpStatus.FORBIDDEN, "Not allowed to access this venue");
    }

    private void requireHostOrAdmin(UserPrincipal principal) {
        if (principal.getRole() != Role.HOST && principal.getRole() != Role.ADMIN) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Access denied");
        }
    }

    private Address mapAddress(AddressRequest request) {
        Address address = new Address();
        applyAddress(address, request);
        return address;
    }

    private void applyAddress(Address address, AddressRequest request) {
        address.setStreet(request.getStreet().trim());
        address.setCity(request.getCity().trim());
        address.setState(request.getState().trim());
        address.setCountry(request.getCountry().trim());
        address.setPincode(request.getPincode().trim());
        address.setEmail(request.getEmail().trim());
        address.setPhone(request.getPhone().trim());
        address.setLatitude(request.getLatitude());
        address.setLongitude(request.getLongitude());
    }

    private void replaceHalls(Venue venue, List<HallRequest> hallRequests) {
        venue.clearHalls();
        if (hallRequests == null || hallRequests.isEmpty()) {
            return;
        }
        for (HallRequest hallRequest : hallRequests) {
            Hall hall = new Hall();
            hall.setName(hallRequest.getName().trim());
            hall.setCapacity(hallRequest.getCapacity());
            hall.setActivities(sanitizeStrings(hallRequest.getActivities()));
            hall.setOfferings(sanitizeStrings(hallRequest.getOfferings()));
            hall.setPricing(mapPricing(hallRequest.getPricing()));
            venue.addHall(hall);
        }
    }

    private Pricing mapPricing(PricingRequest request) {
        if (request == null || request.getAmount() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Hall pricing amount is required");
        }
        if (request.getAmount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Hall pricing amount must be greater than zero");
        }
        Pricing pricing = new Pricing();
        pricing.setAmount(request.getAmount());
        pricing.setCurrency(normalizeCurrency(request.getCurrency()));
        return pricing;
    }

    private String normalizeCurrency(String currency) {
        if (!StringUtils.hasText(currency)) {
            return DEFAULT_CURRENCY;
        }
        String normalized = currency.trim().toUpperCase(Locale.ROOT);
        if (!DEFAULT_CURRENCY.equals(normalized)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Only INR currency is supported");
        }
        return normalized;
    }

    private List<String> sanitizeStrings(List<String> values) {
        if (values == null || values.isEmpty()) {
            return new ArrayList<>();
        }
        List<String> cleaned = new ArrayList<>();
        for (String value : values) {
            if (StringUtils.hasText(value)) {
                cleaned.add(value.trim());
            }
        }
        return cleaned;
    }

    private Pageable sanitizePageable(Pageable pageable) {
        int page = Math.max(pageable.getPageNumber(), 0);
        int size = pageable.getPageSize();
        if (size < 1) {
            size = 20;
        } else if (size > MAX_PAGE_SIZE) {
            size = MAX_PAGE_SIZE;
        }
        Sort sort = pageable.getSort().isSorted() ? pageable.getSort() : Sort.by(Sort.Direction.ASC, "id");
        return PageRequest.of(page, size, sort);
    }

    private String blankToNull(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        return value.trim();
    }

    private VenueResponse toResponse(Venue venue) {
        List<HallResponse> halls = venue.getHalls().stream().map(this::toHallResponse).toList();
        return new VenueResponse(
                venue.getId(),
                venue.getName(),
                toAddressResponse(venue.getAddress()),
                venue.getOwner().getId(),
                venue.getStatus(),
                halls,
                venue.getCreatedAt());
    }

    private AddressResponse toAddressResponse(Address address) {
        return new AddressResponse(
                address.getId(),
                address.getStreet(),
                address.getCity(),
                address.getState(),
                address.getCountry(),
                address.getPincode(),
                address.getEmail(),
                address.getPhone(),
                address.getLatitude(),
                address.getLongitude());
    }

    private HallResponse toHallResponse(Hall hall) {
        return new HallResponse(
                hall.getId(),
                hall.getName(),
                hall.getCapacity(),
                List.copyOf(hall.getActivities()),
                List.copyOf(hall.getOfferings()),
                toPricingResponse(hall.getPricing()));
    }

    private PricingResponse toPricingResponse(Pricing pricing) {
        if (pricing == null) {
            return null;
        }
        return new PricingResponse(pricing.getId(), pricing.getAmount(), pricing.getCurrency());
    }
}
