package com.marketPlace.MarketPlace.controller;

import com.marketPlace.MarketPlace.Config.Security.AdminPrincipal;
import com.marketPlace.MarketPlace.Config.Security.UserPrincipal;
import com.marketPlace.MarketPlace.Service.DeliveryService;
import com.marketPlace.MarketPlace.dtos.DeliveryRequest;
import com.marketPlace.MarketPlace.dtos.DeliveryResponse;
import com.marketPlace.MarketPlace.entity.DeliveryStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/deliveries")
@RequiredArgsConstructor
public class DeliveryController {

    private final DeliveryService deliveryService;

    // ═══════════════════════════════════════════════════════════
    // REQUEST DELIVERY
    // POST /api/v1/deliveries
    // ═══════════════════════════════════════════════════════════

    @PostMapping
    @PreAuthorize("hasRole('USER')")
    public ResponseEntity<DeliveryResponse> requestDelivery(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestBody DeliveryRequest request
    ) {
        UUID userId = principal.getUserId();
        DeliveryResponse response = deliveryService.requestDelivery(request, userId);
        return ResponseEntity.ok(response);
    }

    // ═══════════════════════════════════════════════════════════
    // GET USER DELIVERIES
    // GET /api/v1/deliveries/my
    // ═══════════════════════════════════════════════════════════

    @GetMapping("/my")
    @PreAuthorize("hasRole('USER')")
    public ResponseEntity<List<DeliveryResponse>> getUserDeliveries(
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        UUID userId = principal.getUserId();
        List<DeliveryResponse> response = deliveryService.getUserDeliveries(userId);
        return ResponseEntity.ok(response);
    }

    // ═══════════════════════════════════════════════════════════
    // GET USER DELIVERIES BY STATUS
    // GET /api/v1/deliveries/my?status=SHIPPED
    // ═══════════════════════════════════════════════════════════

    @GetMapping("/my/status")
    @PreAuthorize("hasRole('USER')")
    public ResponseEntity<List<DeliveryResponse>> getUserDeliveriesByStatus(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam DeliveryStatus status
    ) {
        UUID userId = principal.getUserId();
        List<DeliveryResponse> response = deliveryService.getUserDeliveriesByStatus(userId, status);
        return ResponseEntity.ok(response);
    }

    // ═══════════════════════════════════════════════════════════
    // TRACK DELIVERY BY TRACKING NUMBER (public)
    // GET /api/v1/deliveries/track/{trackingNumber}
    // ═══════════════════════════════════════════════════════════

    @GetMapping("/track/{trackingNumber}")
    public ResponseEntity<DeliveryResponse> trackDelivery(
            @PathVariable String trackingNumber
    ) {
        DeliveryResponse response = deliveryService.trackDelivery(trackingNumber);
        return ResponseEntity.ok(response);
    }

    // ═══════════════════════════════════════════════════════════
    // CANCEL DELIVERY
    // PATCH /api/v1/deliveries/{deliveryId}/cancel
    // ═══════════════════════════════════════════════════════════

    @PatchMapping("/{deliveryId}/cancel")
    @PreAuthorize("hasRole('USER')")
    public ResponseEntity<DeliveryResponse> cancelDelivery(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable UUID deliveryId
    ) {
        UUID userId = principal.getUserId();
        DeliveryResponse response = deliveryService.cancelDelivery(deliveryId, userId);
        return ResponseEntity.ok(response);
    }

    // ═══════════════════════════════════════════════════════════
    // SELLER — GET OWN DELIVERIES
    // GET /api/v1/deliveries/seller
    // ═══════════════════════════════════════════════════════════

    @GetMapping("/seller")
    @PreAuthorize("hasRole('SELLER')")
    public ResponseEntity<List<DeliveryResponse>> getSellerDeliveries(
            @AuthenticationPrincipal AdminPrincipal principal
    ) {
        UUID sellerId = principal.getSellerId();
        List<DeliveryResponse> response = deliveryService.getSellerDeliveries(sellerId);
        return ResponseEntity.ok(response);
    }

    // GET /api/v1/deliveries/seller/status?status=SHIPPED
    @GetMapping("/seller/status")
    @PreAuthorize("hasRole('SELLER')")
    public ResponseEntity<List<DeliveryResponse>> getSellerDeliveriesByStatus(
            @AuthenticationPrincipal AdminPrincipal principal,
            @RequestParam DeliveryStatus status
    ) {
        UUID sellerId = principal.getSellerId();
        List<DeliveryResponse> response = deliveryService.getSellerDeliveriesByStatus(sellerId, status);
        return ResponseEntity.ok(response);
    }

    // ═══════════════════════════════════════════════════════════
    // ADMIN — GET ALL DELIVERIES
    // GET /api/v1/deliveries/admin
    // ═══════════════════════════════════════════════════════════

    @GetMapping("/admin")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<DeliveryResponse>> getAllDeliveries() {
        List<DeliveryResponse> response = deliveryService.getAllDeliveries();
        return ResponseEntity.ok(response);
    }

    // GET /api/v1/deliveries/admin/status?status=REQUESTED
    @GetMapping("/admin/status")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<DeliveryResponse>> getDeliveriesByStatus(
            @RequestParam DeliveryStatus status
    ) {
        List<DeliveryResponse> response = deliveryService.getDeliveriesByStatus(status);
        return ResponseEntity.ok(response);
    }

    // ═══════════════════════════════════════════════════════════
    // ADMIN — UPDATE DELIVERY STATUS
    // PATCH /api/v1/deliveries/admin/{deliveryId}/status?status=SHIPPED
    // ═══════════════════════════════════════════════════════════

    @PatchMapping("/admin/{deliveryId}/status")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<DeliveryResponse> updateDeliveryStatus(
            @PathVariable UUID deliveryId,
            @RequestParam DeliveryStatus status
    ) {
        DeliveryResponse response = deliveryService.updateDeliveryStatus(deliveryId, status);
        return ResponseEntity.ok(response);
    }
}