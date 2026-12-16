package com.hostyourevent.service;

import com.hostyourevent.config.UserPrincipal;
import com.hostyourevent.dtos.BookingResponse;
import com.hostyourevent.dtos.CreateBookingRequest;
import com.hostyourevent.dtos.PaymentResponse;
import com.hostyourevent.entity.Booking;
import com.hostyourevent.entity.BookingStatus;
import com.hostyourevent.entity.Hall;
import com.hostyourevent.entity.Payment;
import com.hostyourevent.entity.Role;
import com.hostyourevent.entity.User;
import com.hostyourevent.entity.Venue;
import com.hostyourevent.entity.VenueStatus;
import com.hostyourevent.exceptions.ApiException;
import com.hostyourevent.repository.BookingRepository;
import com.hostyourevent.repository.HallRepository;
import com.hostyourevent.repository.UserRepository;
import com.hostyourevent.repository.VenueRepository;
import java.time.Instant;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class BookingService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final List<BookingStatus> BLOCKING_STATUSES =
            List.of(BookingStatus.REQUESTED, BookingStatus.ACCEPTED, BookingStatus.CONFIRMED);

    private final BookingRepository bookingRepository;
    private final VenueRepository venueRepository;
    private final HallRepository hallRepository;
    private final UserRepository userRepository;

    public BookingService(
            BookingRepository bookingRepository,
            VenueRepository venueRepository,
            HallRepository hallRepository,
            UserRepository userRepository) {
        this.bookingRepository = bookingRepository;
        this.venueRepository = venueRepository;
        this.hallRepository = hallRepository;
        this.userRepository = userRepository;
    }

    @Transactional
    public BookingResponse create(UserPrincipal principal, CreateBookingRequest request) {
        User booker = userRepository.findById(principal.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "User not found"));

        Venue venue = venueRepository.findById(request.getVenueId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Venue not found"));
        if (venue.getStatus() != VenueStatus.ACTIVE) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Venue is not bookable");
        }

        Instant start = request.getStartDateTime();
        Instant end = request.getEndDateTime();
        if (!end.isAfter(start)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "endDateTime must be after startDateTime");
        }

        Set<Long> hallIds = new LinkedHashSet<>(request.getHallIds());
        if (hallIds.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "At least one hall is required");
        }
        if (hallIds.size() != request.getHallIds().size()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Duplicate hallIds are not allowed");
        }

        List<Hall> halls = hallRepository.findByIdInAndVenueId(hallIds, venue.getId());
        if (halls.size() != hallIds.size()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "All halls must belong to the venue");
        }

        int totalCapacity = halls.stream().mapToInt(Hall::getCapacity).sum();
        if (request.getGuestCount() > totalCapacity) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST, "guestCount exceeds total capacity of selected halls");
        }

        assertNoOverlap(hallIds, start, end, null);

        Booking booking = new Booking();
        booking.setVenue(venue);
        booking.setBooker(booker);
        booking.setStartDateTime(start);
        booking.setEndDateTime(end);
        booking.setGuestCount(request.getGuestCount());
        booking.setNotes(blankToNull(request.getNotes()));
        booking.setStatus(BookingStatus.REQUESTED);
        booking.setHalls(new HashSet<>(halls));

        Booking saved = bookingRepository.save(booking);
        return toResponse(loadDetailed(saved.getId()));
    }

    @Transactional(readOnly = true)
    public BookingResponse get(UserPrincipal principal, Long id) {
        Booking booking = loadDetailed(id);
        assertCanView(principal, booking);
        return toResponse(booking);
    }

    @Transactional(readOnly = true)
    public Page<BookingResponse> listMine(UserPrincipal principal, Pageable pageable) {
        Pageable safePageable = sanitizePageable(pageable);
        return bookingRepository.findByBookerId(principal.getId(), safePageable).map(this::toResponse);
    }

    @Transactional(readOnly = true)
    public Page<BookingResponse> listManaged(
            UserPrincipal principal,
            Long hostId,
            String name,
            Long bookingId,
            Long hallId,
            Long venueId,
            BookingStatus status,
            Pageable pageable) {
        requireHostOrAdmin(principal);

        Long ownerScope;
        if (principal.getRole() == Role.HOST) {
            if (hostId != null && !hostId.equals(principal.getId())) {
                throw new ApiException(HttpStatus.FORBIDDEN, "Hosts can only filter by their own hostId");
            }
            ownerScope = principal.getId();
        } else {
            ownerScope = hostId;
        }

        BookingStatus effectiveStatus = status != null ? status : BookingStatus.REQUESTED;
        Pageable safePageable = sanitizePageable(pageable);
        return bookingRepository
                .findManaged(
                        ownerScope,
                        venueId,
                        bookingId,
                        hallId,
                        blankToNull(name),
                        effectiveStatus,
                        safePageable)
                .map(this::toResponse);
    }

    @Transactional
    public BookingResponse accept(UserPrincipal principal, Long id) {
        Booking booking = loadDetailed(id);
        assertCanManageVenueBooking(principal, booking);
        if (booking.getStatus() != BookingStatus.REQUESTED) {
            throw new ApiException(HttpStatus.CONFLICT, "Only REQUESTED bookings can be accepted");
        }

        Set<Long> hallIds = booking.getHalls().stream().map(Hall::getId).collect(Collectors.toSet());
        assertNoOverlap(hallIds, booking.getStartDateTime(), booking.getEndDateTime(), booking.getId());

        booking.setStatus(BookingStatus.ACCEPTED);
        return toResponse(booking);
    }

    @Transactional
    public BookingResponse reject(UserPrincipal principal, Long id) {
        Booking booking = loadDetailed(id);
        assertCanManageVenueBooking(principal, booking);
        if (booking.getStatus() != BookingStatus.REQUESTED) {
            throw new ApiException(HttpStatus.CONFLICT, "Only REQUESTED bookings can be rejected");
        }
        booking.setStatus(BookingStatus.REJECTED);
        return toResponse(booking);
    }

    Booking loadDetailed(Long id) {
        return bookingRepository
                .findDetailedById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Booking not found"));
    }

    void assertIsBooker(UserPrincipal principal, Booking booking) {
        if (!principal.getId().equals(booking.getBooker().getId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only the booker can perform this action");
        }
    }

    BookingResponse toResponse(Booking booking) {
        List<Long> hallIds = booking.getHalls().stream().map(Hall::getId).sorted().toList();
        return new BookingResponse(
                booking.getId(),
                booking.getVenue().getId(),
                booking.getVenue().getName(),
                booking.getBooker().getId(),
                booking.getBooker().getFullName(),
                hallIds,
                booking.getStartDateTime(),
                booking.getEndDateTime(),
                booking.getGuestCount(),
                booking.getNotes(),
                booking.getStatus(),
                booking.getCreatedAt(),
                toPaymentResponse(booking.getPayment()));
    }

    private PaymentResponse toPaymentResponse(Payment payment) {
        if (payment == null) {
            return null;
        }
        return new PaymentResponse(
                payment.getId(),
                payment.getAmount(),
                payment.getCurrency(),
                payment.getProvider(),
                payment.getProviderOrderId(),
                payment.getProviderPaymentId(),
                payment.getStatus());
    }

    private void assertNoOverlap(Set<Long> hallIds, Instant start, Instant end, Long excludeBookingId) {
        boolean conflict = bookingRepository.existsOverlapping(
                hallIds, start, end, BLOCKING_STATUSES, excludeBookingId);
        if (conflict) {
            throw new ApiException(HttpStatus.CONFLICT, "Selected halls are not available for this time range");
        }
    }

    private void assertCanView(UserPrincipal principal, Booking booking) {
        if (principal.getRole() == Role.ADMIN) {
            return;
        }
        if (principal.getId().equals(booking.getBooker().getId())) {
            return;
        }
        if (principal.getRole() == Role.HOST
                && booking.getVenue().getOwner() != null
                && principal.getId().equals(booking.getVenue().getOwner().getId())) {
            return;
        }
        throw new ApiException(HttpStatus.FORBIDDEN, "Not allowed to view this booking");
    }

    private void assertCanManageVenueBooking(UserPrincipal principal, Booking booking) {
        if (principal.getRole() == Role.ADMIN) {
            return;
        }
        if (principal.getRole() == Role.HOST
                && booking.getVenue().getOwner() != null
                && principal.getId().equals(booking.getVenue().getOwner().getId())) {
            return;
        }
        throw new ApiException(HttpStatus.FORBIDDEN, "Not allowed to manage this booking");
    }

    private void requireHostOrAdmin(UserPrincipal principal) {
        if (principal.getRole() != Role.HOST && principal.getRole() != Role.ADMIN) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Access denied");
        }
    }

    private Pageable sanitizePageable(Pageable pageable) {
        int page = Math.max(pageable.getPageNumber(), 0);
        int size = pageable.getPageSize();
        if (size < 1) {
            size = 20;
        } else if (size > MAX_PAGE_SIZE) {
            size = MAX_PAGE_SIZE;
        }
        Sort sort = pageable.getSort().isSorted()
                ? pageable.getSort()
                : Sort.by(Sort.Direction.DESC, "createdAt");
        return PageRequest.of(page, size, sort);
    }

    private String blankToNull(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        return value.trim();
    }
}
