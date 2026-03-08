package com.marketPlace.MarketPlace.controller;

import com.marketPlace.MarketPlace.Config.Security.AdminPrincipal;
import com.marketPlace.MarketPlace.Service.SellerProductService;
import com.marketPlace.MarketPlace.dtos.*;
import com.marketPlace.MarketPlace.entity.Enums.ProductStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/seller")
@RequiredArgsConstructor
public class SellerProductController {

    private final SellerProductService sellerProductService;

    // ═══════════════════════════════════════════════════════════
    // CATEGORY MANAGEMENT
    // ═══════════════════════════════════════════════════════════

    // POST /api/v1/seller/categories
    @PostMapping(value = "/categories", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('SELLER')")
    public ResponseEntity<CategoryResponse> createCategory(
            @AuthenticationPrincipal AdminPrincipal principal,
            @RequestPart("data") CreateCategoryRequest request,
            @RequestPart(value = "icon", required = false) MultipartFile iconFile
    ) throws IOException {
        UUID sellerId = principal.getSellerId();
        CategoryResponse response = sellerProductService.createCategory(request, iconFile, sellerId);
        return ResponseEntity.ok(response);
    }

    // PUT /api/v1/seller/categories/{categoryId}
    @PutMapping(value = "/categories/{categoryId}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('SELLER')")
    public ResponseEntity<CategoryResponse> updateCategory(
            @AuthenticationPrincipal AdminPrincipal principal,
            @PathVariable UUID categoryId,
            @RequestPart("data") CreateCategoryRequest request,
            @RequestPart(value = "icon", required = false) MultipartFile iconFile
    ) throws IOException {
        UUID sellerId = principal.getSellerId();
        CategoryResponse response = sellerProductService.updateCategory(categoryId, request, iconFile, sellerId);
        return ResponseEntity.ok(response);
    }

    // DELETE /api/v1/seller/categories/{categoryId}
    @DeleteMapping("/categories/{categoryId}")
    @PreAuthorize("hasRole('SELLER')")
    public ResponseEntity<String> deleteCategory(
            @AuthenticationPrincipal AdminPrincipal principal,
            @PathVariable UUID categoryId
    ) throws IOException {
        UUID sellerId = principal.getSellerId();
        String message = sellerProductService.deleteCategory(categoryId, sellerId);
        return ResponseEntity.ok(message);
    }

    // GET /api/v1/seller/categories
    @GetMapping("/categories")
    @PreAuthorize("hasRole('SELLER')")
    public ResponseEntity<List<CategoryResponse>> getSellerCategories(
            @AuthenticationPrincipal AdminPrincipal principal
    ) {
        UUID sellerId = principal.getSellerId();
        List<CategoryResponse> response = sellerProductService.getSellerCategories(sellerId);
        return ResponseEntity.ok(response);
    }

    // ═══════════════════════════════════════════════════════════
    // PRODUCT MANAGEMENT — SELLER
    // ═══════════════════════════════════════════════════════════

    // POST /api/v1/seller/products
    @PostMapping(value = "/products", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('SELLER')")
    public ResponseEntity<CreateProductResponse> addProduct(
            @AuthenticationPrincipal AdminPrincipal principal,
            @RequestPart("data") CreateProductRequest request,
            @RequestPart(value = "images", required = false) List<MultipartFile> images
    ) throws IOException {
        UUID sellerId = principal.getSellerId();
        CreateProductResponse response = sellerProductService.addProduct(request, images, sellerId);
        return ResponseEntity.ok(response);
    }

    // PUT /api/v1/seller/products/{productId}
    @PutMapping(value = "/products/{productId}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('SELLER')")
    public ResponseEntity<CreateProductResponse> updateProduct(
            @AuthenticationPrincipal AdminPrincipal principal,
            @PathVariable UUID productId,
            @RequestPart("data") UpdateProductRequest request,
            @RequestPart(value = "images", required = false) List<MultipartFile> newImages
    ) throws IOException {
        UUID sellerId = principal.getSellerId();
        CreateProductResponse response = sellerProductService.updateProduct(productId, request, newImages, sellerId);
        return ResponseEntity.ok(response);
    }

    // PUT /api/v1/seller/products/{productId}/images/replace
    @PutMapping(value = "/products/{productId}/images/replace", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('SELLER')")
    public ResponseEntity<CreateProductResponse> replaceAllImages(
            @AuthenticationPrincipal AdminPrincipal principal,
            @PathVariable UUID productId,
            @RequestPart("images") List<MultipartFile> newImages
    ) throws IOException {
        UUID sellerId = principal.getSellerId();
        CreateProductResponse response = sellerProductService.replaceAllImages(productId, newImages, sellerId);
        return ResponseEntity.ok(response);
    }

    // PATCH /api/v1/seller/products/{productId}/stock?stock=50
    @PatchMapping("/products/{productId}/stock")
    @PreAuthorize("hasRole('SELLER')")
    public ResponseEntity<CreateProductResponse> updateStock(
            @AuthenticationPrincipal AdminPrincipal principal,
            @PathVariable UUID productId,
            @RequestParam int stock
    ) {
        UUID sellerId = principal.getSellerId();
        CreateProductResponse response = sellerProductService.updateStock(productId, stock, sellerId);
        return ResponseEntity.ok(response);
    }

    // PATCH /api/v1/seller/products/{productId}/status?status=INACTIVE
    @PatchMapping("/products/{productId}/status")
    @PreAuthorize("hasRole('SELLER')")
    public ResponseEntity<CreateProductResponse> updateProductStatus(
            @AuthenticationPrincipal AdminPrincipal principal,
            @PathVariable UUID productId,
            @RequestParam ProductStatus status
    ) {
        UUID sellerId = principal.getSellerId();
        CreateProductResponse response = sellerProductService.updateProductStatus(productId, status, sellerId);
        return ResponseEntity.ok(response);
    }

    // DELETE /api/v1/seller/products/{productId}
    @DeleteMapping("/products/{productId}")
    @PreAuthorize("hasRole('SELLER')")
    public ResponseEntity<String> deleteProduct(
            @AuthenticationPrincipal AdminPrincipal principal,
            @PathVariable UUID productId
    ) throws IOException {
        UUID sellerId = principal.getSellerId();
        String message = sellerProductService.deleteProduct(productId, sellerId);
        return ResponseEntity.ok(message);
    }

    // ═══════════════════════════════════════════════════════════
    // SELLER — VIEW OWN PRODUCTS
    // ═══════════════════════════════════════════════════════════

    // GET /api/v1/seller/products
    @GetMapping("/products")
    @PreAuthorize("hasRole('SELLER')")
    public ResponseEntity<List<ProductSummaryResponse>> getMyProducts(
            @AuthenticationPrincipal AdminPrincipal principal
    ) {
        UUID sellerId = principal.getSellerId();
        List<ProductSummaryResponse> response = sellerProductService.getMyProducts(sellerId);
        return ResponseEntity.ok(response);
    }

    // GET /api/v1/seller/products/status?status=ACTIVE
    @GetMapping("/products/status")
    @PreAuthorize("hasRole('SELLER')")
    public ResponseEntity<List<ProductSummaryResponse>> getMyProductsByStatus(
            @AuthenticationPrincipal AdminPrincipal principal,
            @RequestParam ProductStatus status
    ) {
        UUID sellerId = principal.getSellerId();
        List<ProductSummaryResponse> response = sellerProductService.getMyProductsByStatus(sellerId, status);
        return ResponseEntity.ok(response);
    }

    // GET /api/v1/seller/products/low-stock?threshold=5
    @GetMapping("/products/low-stock")
    @PreAuthorize("hasRole('SELLER')")
    public ResponseEntity<List<ProductSummaryResponse>> getLowStockProducts(
            @AuthenticationPrincipal AdminPrincipal principal,
            @RequestParam(defaultValue = "5") int threshold
    ) {
        UUID sellerId = principal.getSellerId();
        List<ProductSummaryResponse> response = sellerProductService.getLowStockProducts(sellerId, threshold);
        return ResponseEntity.ok(response);
    }

    // ═══════════════════════════════════════════════════════════
    // PUBLIC — PRODUCT BROWSING (no auth required)
    // ═══════════════════════════════════════════════════════════

    // GET /api/v1/seller/products/{productId}
    @GetMapping("/products/{productId}")
    public ResponseEntity<ProductDetailsResponse> getProductDetails(
            @PathVariable UUID productId
    ) {
        ProductDetailsResponse response = sellerProductService.getProductDetails(productId);
        return ResponseEntity.ok(response);
    }

    // GET /api/v1/seller/products/category/{slug}
    @GetMapping("/products/category/{slug}")
    public ResponseEntity<List<ProductSummaryResponse>> getProductsByCategory(
            @PathVariable String slug
    ) {
        List<ProductSummaryResponse> response = sellerProductService.getProductsByCategory(slug);
        return ResponseEntity.ok(response);
    }

    // GET /api/v1/seller/products/search?keyword=shoe&brand=Nike&minPrice=50&maxPrice=200
    @GetMapping("/products/search")
    public ResponseEntity<List<ProductSummaryResponse>> searchProducts(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String brand,
            @RequestParam(required = false) BigDecimal minPrice,
            @RequestParam(required = false) BigDecimal maxPrice
    ) {
        List<ProductSummaryResponse> response = sellerProductService.searchProducts(keyword, brand, minPrice, maxPrice);
        return ResponseEntity.ok(response);
    }

    // GET /api/v1/seller/products/search/global?keyword=adidas
    @GetMapping("/products/search/global")
    public ResponseEntity<List<ProductSummaryResponse>> globalSearch(
            @RequestParam String keyword
    ) {
        List<ProductSummaryResponse> response = sellerProductService.globalSearch(keyword);
        return ResponseEntity.ok(response);
    }

    // GET /api/v1/seller/products/trending
    @GetMapping("/products/trending")
    public ResponseEntity<List<ProductSummaryResponse>> getTopTrendingProducts() {
        List<ProductSummaryResponse> response = sellerProductService.getTopTrendingProducts();
        return ResponseEntity.ok(response);
    }

    // GET /api/v1/seller/products/discounted
    @GetMapping("/products/discounted")
    public ResponseEntity<List<ProductSummaryResponse>> getDiscountedProducts() {
        List<ProductSummaryResponse> response = sellerProductService.getDiscountedProducts();
        return ResponseEntity.ok(response);
    }
}