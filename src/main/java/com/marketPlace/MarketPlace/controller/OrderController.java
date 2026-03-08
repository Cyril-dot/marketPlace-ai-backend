package com.marketPlace.MarketPlace.controller;

import com.marketPlace.MarketPlace.Config.Security.AdminPrincipal;
import com.marketPlace.MarketPlace.Config.Security.UserPrincipal;
import com.marketPlace.MarketPlace.Service.OrderService;
import com.marketPlace.MarketPlace.dtos.OrderResponse;
import com.marketPlace.MarketPlace.entity.Enums.OrderStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/orders")
@RequiredArgsConstructor
public class OrderController {

    private final OrderService orderService;

    // ═══════════════════════════════════════════════════════════
    // USER — PLACE ORDER
    // POST /api/v1/orders
    // ═══════════════════════════════════════════════════════════

    @PostMapping
    @PreAuthorize("hasRole('USER')")
    public ResponseEntity<OrderResponse> placeOrder(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam String deliveryAddress,
            @RequestParam(required = false) String notes
    ) {
        UUID userId = principal.getUserId();
        OrderResponse response = orderService.placeOrder(userId, deliveryAddress, notes);
        return ResponseEntity.ok(response);
    }

    // ═══════════════════════════════════════════════════════════
    // USER — VIEW MY ORDERS
    // GET /api/v1/orders/my
    // ═══════════════════════════════════════════════════════════

    @GetMapping("/my")
    @PreAuthorize("hasRole('USER')")
    public ResponseEntity<List<OrderResponse>> getUserOrders(
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        UUID userId = principal.getUserId();
        List<OrderResponse> response = orderService.getUserOrders(userId);
        return ResponseEntity.ok(response);
    }

    // GET /api/v1/orders/my/{orderId}
    @GetMapping("/my/{orderId}")
    @PreAuthorize("hasRole('USER')")
    public ResponseEntity<OrderResponse> getOrderDetails(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable UUID orderId
    ) {
        UUID userId = principal.getUserId();
        OrderResponse response = orderService.getOrderDetails(orderId, userId);
        return ResponseEntity.ok(response);
    }

    // GET /api/v1/orders/my/status?status=PENDING
    @GetMapping("/my/status")
    @PreAuthorize("hasRole('USER')")
    public ResponseEntity<List<OrderResponse>> getUserOrdersByStatus(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam OrderStatus status
    ) {
        UUID userId = principal.getUserId();
        List<OrderResponse> response = orderService.getUserOrdersByStatus(userId, status);
        return ResponseEntity.ok(response);
    }

    // ═══════════════════════════════════════════════════════════
    // SELLER — VIEW THEIR ORDERS
    // GET /api/v1/orders/seller
    // ═══════════════════════════════════════════════════════════

    @GetMapping("/seller")
    @PreAuthorize("hasRole('SELLER')")
    public ResponseEntity<List<OrderResponse>> getSellerOrders(
            @AuthenticationPrincipal AdminPrincipal principal
    ) {
        UUID sellerId = principal.getSellerId();
        List<OrderResponse> response = orderService.getSellerOrders(sellerId);
        return ResponseEntity.ok(response);
    }

    // GET /api/v1/orders/seller/status?status=CONFIRMED
    @GetMapping("/seller/status")
    @PreAuthorize("hasRole('SELLER')")
    public ResponseEntity<List<OrderResponse>> getSellerOrdersByStatus(
            @AuthenticationPrincipal AdminPrincipal principal,
            @RequestParam OrderStatus status
    ) {
        UUID sellerId = principal.getSellerId();
        List<OrderResponse> response = orderService.getSellerOrdersByStatus(sellerId, status);
        return ResponseEntity.ok(response);
    }

    // ═══════════════════════════════════════════════════════════
    // ADMIN — VIEW ALL ORDERS
    // GET /api/v1/orders/admin
    // ═══════════════════════════════════════════════════════════

    @GetMapping("/admin")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<OrderResponse>> getAllOrders() {
        List<OrderResponse> response = orderService.getAllOrders();
        return ResponseEntity.ok(response);
    }

    // GET /api/v1/orders/admin/status?status=SHIPPED
    @GetMapping("/admin/status")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<OrderResponse>> getOrdersByStatus(
            @RequestParam OrderStatus status
    ) {
        List<OrderResponse> response = orderService.getOrdersByStatus(status);
        return ResponseEntity.ok(response);
    }

    // GET /api/v1/orders/admin/today
    @GetMapping("/admin/today")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<OrderResponse>> getOrdersToday() {
        List<OrderResponse> response = orderService.getOrdersToday();
        return ResponseEntity.ok(response);
    }

    // GET /api/v1/orders/admin/this-week
    @GetMapping("/admin/this-week")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<OrderResponse>> getOrdersThisWeek() {
        List<OrderResponse> response = orderService.getOrdersThisWeek();
        return ResponseEntity.ok(response);
    }

    // GET /api/v1/orders/admin/this-month
    @GetMapping("/admin/this-month")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<OrderResponse>> getOrdersThisMonth() {
        List<OrderResponse> response = orderService.getOrdersThisMonth();
        return ResponseEntity.ok(response);
    }

    // GET /api/v1/orders/admin/range?from=2024-01-01T00:00:00&to=2024-01-31T23:59:59
    @GetMapping("/admin/range")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<OrderResponse>> getOrdersByDateRange(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime to
    ) {
        List<OrderResponse> response = orderService.getOrdersByDateRange(from, to);
        return ResponseEntity.ok(response);
    }

    // ═══════════════════════════════════════════════════════════
    // ADMIN — DASHBOARD SUMMARY
    // GET /api/v1/orders/admin/summary
    // ═══════════════════════════════════════════════════════════

    @GetMapping("/admin/summary")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Map<String, Object>> getOrderSummary() {
        Map<String, Object> summary = orderService.getOrderSummary();
        return ResponseEntity.ok(summary);
    }

    // GET /api/v1/orders/admin/chart/daily
    @GetMapping("/admin/chart/daily")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Map<String, Long>> getOrderCountPerDayLastWeek() {
        Map<String, Long> chart = orderService.getOrderCountPerDayLastWeek();
        return ResponseEntity.ok(chart);
    }

    // ═══════════════════════════════════════════════════════════
    // ADMIN — STATUS MANAGEMENT
    // PATCH /api/v1/orders/admin/{orderId}/status?status=SHIPPED
    // ═══════════════════════════════════════════════════════════

    @PatchMapping("/admin/{orderId}/status")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<OrderResponse> updateOrderStatus(
            @PathVariable UUID orderId,
            @RequestParam OrderStatus status
    ) {
        OrderResponse response = orderService.updateOrderStatus(orderId, status);
        return ResponseEntity.ok(response);
    }

    // PATCH /api/v1/orders/admin/{orderId}/cancel
    @PatchMapping("/admin/{orderId}/cancel")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<OrderResponse> cancelOrder(
            @PathVariable UUID orderId
    ) {
        OrderResponse response = orderService.cancelOrder(orderId);
        return ResponseEntity.ok(response);
    }
}