package com.marketPlace.MarketPlace.controller;

import com.marketPlace.MarketPlace.Service.UserProductService;
import com.marketPlace.MarketPlace.dtos.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/products")
@RequiredArgsConstructor
public class UserProductController {

    private final UserProductService userProductService;

    // ═══════════════════════════════════════════════════════════
    // HOME PAGE FEED
    // GET /api/v1/products/home
    // ═══════════════════════════════════════════════════════════

    @GetMapping("/home")
    public ResponseEntity<HomePageResponse> getHomePage() {
        HomePageResponse response = userProductService.getHomePage();
        return ResponseEntity.ok(response);
    }

    // ═══════════════════════════════════════════════════════════
    // FEATURED / TRENDING / NEW ARRIVALS / DISCOUNTED
    // ═══════════════════════════════════════════════════════════

    // GET /api/v1/products/featured
    @GetMapping("/featured")
    public ResponseEntity<List<ProductSummaryResponse>> getFeaturedProducts() {
        return ResponseEntity.ok(userProductService.getFeaturedProducts());
    }

    // GET /api/v1/products/new-arrivals
    @GetMapping("/new-arrivals")
    public ResponseEntity<List<ProductSummaryResponse>> getNewArrivals() {
        return ResponseEntity.ok(userProductService.getNewArrivals());
    }

    // GET /api/v1/products/trending
    @GetMapping("/trending")
    public ResponseEntity<List<ProductSummaryResponse>> getTrendingProducts() {
        return ResponseEntity.ok(userProductService.getTrendingProducts());
    }

    // GET /api/v1/products/discounted
    @GetMapping("/discounted")
    public ResponseEntity<List<ProductSummaryResponse>> getDiscountedProducts() {
        return ResponseEntity.ok(userProductService.getDiscountedProducts());
    }

    // ═══════════════════════════════════════════════════════════
    // CATEGORIES
    // GET /api/v1/products/categories
    // ═══════════════════════════════════════════════════════════

    @GetMapping("/categories")
    public ResponseEntity<List<CategoryResponse>> getAllCategories() {
        return ResponseEntity.ok(userProductService.getAllCategories());
    }

    // GET /api/v1/products/categories/{slug}
    @GetMapping("/categories/{slug}")
    public ResponseEntity<CategoryProductsResponse> getProductsByCategory(
            @PathVariable String slug
    ) {
        CategoryProductsResponse response = userProductService.getProductsByCategory(slug);
        return ResponseEntity.ok(response);
    }

    // ═══════════════════════════════════════════════════════════
    // PRODUCT DETAILS
    // GET /api/v1/products/{productId}
    // ═══════════════════════════════════════════════════════════

    @GetMapping("/{productId}")
    public ResponseEntity<ProductDetailsResponse> getProductDetails(
            @PathVariable UUID productId
    ) {
        ProductDetailsResponse response = userProductService.getProductDetails(productId);
        return ResponseEntity.ok(response);
    }

    // ═══════════════════════════════════════════════════════════
    // FILTER ENDPOINTS
    // ═══════════════════════════════════════════════════════════

    // GET /api/v1/products/brand/{brand}
    @GetMapping("/brand/{brand}")
    public ResponseEntity<List<ProductSummaryResponse>> getProductsByBrand(
            @PathVariable String brand
    ) {
        return ResponseEntity.ok(userProductService.getProductsByBrand(brand));
    }

    // GET /api/v1/products/price-range?min=10&max=500
    @GetMapping("/price-range")
    public ResponseEntity<List<ProductSummaryResponse>> getProductsByPriceRange(
            @RequestParam BigDecimal min,
            @RequestParam BigDecimal max
    ) {
        return ResponseEntity.ok(userProductService.getProductsByPriceRange(min, max));
    }

    // ═══════════════════════════════════════════════════════════
    // SELLER STORE
    // GET /api/v1/products/store/{sellerId}
    // ═══════════════════════════════════════════════════════════

    @GetMapping("/store/{sellerId}")
    public ResponseEntity<SellerStoreResponse> getSellerStore(
            @PathVariable UUID sellerId
    ) {
        SellerStoreResponse response = userProductService.getSellerStore(sellerId);
        return ResponseEntity.ok(response);
    }

    // ═══════════════════════════════════════════════════════════
    // SEARCH
    // ═══════════════════════════════════════════════════════════

    // GET /api/v1/products/search?keyword=adidas
    @GetMapping("/search")
    public ResponseEntity<SearchResultResponse> globalSearch(
            @RequestParam String keyword
    ) {
        SearchResultResponse response = userProductService.globalSearch(keyword);
        return ResponseEntity.ok(response);
    }

    // GET /api/v1/products/search/filter?keyword=shoe&brand=Nike&minPrice=50&maxPrice=200&categorySlug=footwear
    @GetMapping("/search/filter")
    public ResponseEntity<SearchResultResponse> searchWithFilters(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String brand,
            @RequestParam(required = false) BigDecimal minPrice,
            @RequestParam(required = false) BigDecimal maxPrice,
            @RequestParam(required = false) String categorySlug
    ) {
        SearchResultResponse response = userProductService.searchWithFilters(
                keyword, brand, minPrice, maxPrice, categorySlug);
        return ResponseEntity.ok(response);
    }

    // GET /api/v1/products/search/location?location=Accra&keyword=shoes
    @GetMapping("/search/location")
    public ResponseEntity<SearchResultResponse> searchByLocation(
            @RequestParam String location,
            @RequestParam(required = false) String keyword
    ) {
        SearchResultResponse response = userProductService.searchByLocation(location, keyword);
        return ResponseEntity.ok(response);
    }
}