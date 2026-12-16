package com.hostyourevent.controller;

import com.hostyourevent.config.UserPrincipal;
import com.hostyourevent.dtos.BookingResponse;
import com.hostyourevent.dtos.ConfirmPaymentRequest;
import com.hostyourevent.dtos.CreateBookingRequest;
import com.hostyourevent.dtos.InitiatePaymentResponse;
import com.hostyourevent.entity.BookingStatus;
import com.hostyourevent.exceptions.ApiException;
import com.hostyourevent.service.BookingService;
import com.hostyourevent.service.PaymentService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/bookings")
public class BookingController {

    private final BookingService bookingService;
    private final PaymentService paymentService;

    public BookingController(BookingService bookingService, PaymentService paymentService) {
        this.bookingService = bookingService;
        this.paymentService = paymentService;
    }

    @PostMapping
    public ResponseEntity<BookingResponse> create(
            Authentication authentication, @Valid @RequestBody CreateBookingRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(bookingService.create(requirePrincipal(authentication), request));
    }

    @GetMapping("/mine")
    public ResponseEntity<Page<BookingResponse>> mine(
            Authentication authentication, @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(bookingService.listMine(requirePrincipal(authentication), pageable));
    }

    @GetMapping("/manage")
    public ResponseEntity<Page<BookingResponse>> manage(
            Authentication authentication,
            @RequestParam(required = false) Long hostId,
            @RequestParam(required = false) String name,
            @RequestParam(required = false) Long bookingId,
            @RequestParam(required = false) Long hallId,
            @RequestParam(required = false) Long venueId,
            @RequestParam(required = false) BookingStatus status,
            @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(bookingService.listManaged(
                requirePrincipal(authentication),
                hostId,
                name,
                bookingId,
                hallId,
                venueId,
                status,
                pageable));
    }

    @GetMapping("/{id}")
    public ResponseEntity<BookingResponse> get(Authentication authentication, @PathVariable Long id) {
        return ResponseEntity.ok(bookingService.get(requirePrincipal(authentication), id));
    }

    @PostMapping("/{id}/accept")
    public ResponseEntity<BookingResponse> accept(Authentication authentication, @PathVariable Long id) {
        return ResponseEntity.ok(bookingService.accept(requirePrincipal(authentication), id));
    }

    @PostMapping("/{id}/reject")
    public ResponseEntity<BookingResponse> reject(Authentication authentication, @PathVariable Long id) {
        return ResponseEntity.ok(bookingService.reject(requirePrincipal(authentication), id));
    }

    @PostMapping("/{id}/payments/initiate")
    public ResponseEntity<InitiatePaymentResponse> initiatePayment(
            Authentication authentication, @PathVariable Long id) {
        return ResponseEntity.ok(paymentService.initiate(requirePrincipal(authentication), id));
    }

    @PostMapping("/{id}/payments/confirm")
    public ResponseEntity<BookingResponse> confirmPayment(
            Authentication authentication,
            @PathVariable Long id,
            @Valid @RequestBody ConfirmPaymentRequest request) {
        return ResponseEntity.ok(paymentService.confirm(requirePrincipal(authentication), id, request));
    }

    private UserPrincipal requirePrincipal(Authentication authentication) {
        if (authentication == null || !(authentication.getPrincipal() instanceof UserPrincipal principal)) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        return principal;
    }
}
