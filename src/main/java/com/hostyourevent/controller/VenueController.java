package com.hostyourevent.controller;

import com.hostyourevent.config.UserPrincipal;
import com.hostyourevent.dtos.CreateVenueRequest;
import com.hostyourevent.dtos.PricingRequest;
import com.hostyourevent.dtos.PricingResponse;
import com.hostyourevent.dtos.UpdateVenueRequest;
import com.hostyourevent.dtos.UpdateVenueStatusRequest;
import com.hostyourevent.dtos.VenueResponse;
import com.hostyourevent.exceptions.ApiException;
import com.hostyourevent.service.VenueService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/venues")
public class VenueController {

    private final VenueService venueService;

    public VenueController(VenueService venueService) {
        this.venueService = venueService;
    }

    @PostMapping
    public ResponseEntity<VenueResponse> create(
            Authentication authentication, @Valid @RequestBody CreateVenueRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(venueService.create(requirePrincipal(authentication), request));
    }

    @GetMapping
    public ResponseEntity<Page<VenueResponse>> list(
            Authentication authentication,
            @RequestParam(required = false) String name,
            @RequestParam(required = false) String city,
            @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(
                venueService.list(requirePrincipal(authentication), name, city, pageable));
    }

    @GetMapping("/{id}")
    public ResponseEntity<VenueResponse> get(Authentication authentication, @PathVariable Long id) {
        return ResponseEntity.ok(venueService.get(requirePrincipal(authentication), id));
    }

    @PutMapping("/{id}")
    public ResponseEntity<VenueResponse> update(
            Authentication authentication,
            @PathVariable Long id,
            @Valid @RequestBody UpdateVenueRequest request) {
        return ResponseEntity.ok(venueService.update(requirePrincipal(authentication), id, request));
    }

    @PatchMapping("/{id}/status")
    public ResponseEntity<VenueResponse> updateStatus(
            Authentication authentication,
            @PathVariable Long id,
            @Valid @RequestBody UpdateVenueStatusRequest request) {
        return ResponseEntity.ok(venueService.updateStatus(requirePrincipal(authentication), id, request));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<VenueResponse> delete(Authentication authentication, @PathVariable Long id) {
        return ResponseEntity.ok(venueService.softDelete(requirePrincipal(authentication), id));
    }

    @PutMapping("/{venueId}/halls/{hallId}/pricing")
    public ResponseEntity<PricingResponse> updateHallPricing(
            Authentication authentication,
            @PathVariable Long venueId,
            @PathVariable Long hallId,
            @Valid @RequestBody PricingRequest request) {
        return ResponseEntity.ok(
                venueService.updateHallPricing(requirePrincipal(authentication), venueId, hallId, request));
    }

    private UserPrincipal requirePrincipal(Authentication authentication) {
        if (authentication == null || !(authentication.getPrincipal() instanceof UserPrincipal principal)) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        return principal;
    }
}
