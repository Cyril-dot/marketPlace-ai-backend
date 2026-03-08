package com.marketPlace.MarketPlace.controller;

import com.marketPlace.MarketPlace.Config.Security.UserPrincipal;
import com.marketPlace.MarketPlace.Service.CartService;
import com.marketPlace.MarketPlace.dtos.AddToCartRequest;
import com.marketPlace.MarketPlace.dtos.CartResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/cart")
@RequiredArgsConstructor
@PreAuthorize("hasRole('USER')")
public class CartController {

    private final CartService cartService;

    // ═══════════════════════════════════════════════════════════
    // ADD TO CART
    // POST /api/v1/cart
    // ═══════════════════════════════════════════════════════════

    @PostMapping
    public ResponseEntity<CartResponse> addToCart(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestBody AddToCartRequest request
    ) {
        UUID userId = principal.getUserId();
        CartResponse response = cartService.addToCart(userId, request);
        return ResponseEntity.ok(response);
    }

    // ═══════════════════════════════════════════════════════════
    // VIEW CART
    // GET /api/v1/cart
    // ═══════════════════════════════════════════════════════════

    @GetMapping
    public ResponseEntity<CartResponse> getCart(
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        UUID userId = principal.getUserId();
        CartResponse response = cartService.getCart(userId);
        return ResponseEntity.ok(response);
    }

    // ═══════════════════════════════════════════════════════════
    // UPDATE QUANTITY
    // PATCH /api/v1/cart/{cartItemId}?quantity=3
    // ═══════════════════════════════════════════════════════════

    @PatchMapping("/{cartItemId}")
    public ResponseEntity<CartResponse> updateQuantity(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable UUID cartItemId,
            @RequestParam int quantity
    ) {
        UUID userId = principal.getUserId();
        CartResponse response = cartService.updateQuantity(userId, cartItemId, quantity);
        return ResponseEntity.ok(response);
    }

    // ═══════════════════════════════════════════════════════════
    // REMOVE SINGLE ITEM
    // DELETE /api/v1/cart/{cartItemId}
    // ═══════════════════════════════════════════════════════════

    @DeleteMapping("/{cartItemId}")
    public ResponseEntity<CartResponse> removeFromCart(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable UUID cartItemId
    ) {
        UUID userId = principal.getUserId();
        CartResponse response = cartService.removeFromCart(userId, cartItemId);
        return ResponseEntity.ok(response);
    }

    // ═══════════════════════════════════════════════════════════
    // CLEAR ENTIRE CART
    // DELETE /api/v1/cart
    // ═══════════════════════════════════════════════════════════

    @DeleteMapping
    public ResponseEntity<Map<String, String>> clearCart(
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        UUID userId = principal.getUserId();
        cartService.clearCart(userId);
        return ResponseEntity.ok(Map.of("message", "Cart cleared successfully"));
    }

    // ═══════════════════════════════════════════════════════════
    // CART ITEM COUNT (for badge)
    // GET /api/v1/cart/count
    // ═══════════════════════════════════════════════════════════

    @GetMapping("/count")
    public ResponseEntity<Map<String, Long>> getCartItemCount(
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        UUID userId = principal.getUserId();
        long count = cartService.getCartItemCount(userId);
        return ResponseEntity.ok(Map.of("count", count));
    }
}