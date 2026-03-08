package com.marketPlace.MarketPlace.dtos;// ─── Updated ProductDetailsResponse ──────────────────────────────────────────

import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Data
@Builder
public class ProductDetailsResponse {
    private UUID id;
    private String name;
    private BigDecimal price;
    private String productDescription;
    private boolean isDiscounted;
    private BigDecimal discountPrice;
    private Integer stock;
    private String brand;
    private String productStatus;
    private Integer viewsCount;
    private CategoryResponse category;
    private List<ProductImageResponse> images;
    private SellerSummaryResponse seller;
    private List<ProductSummaryResponse> relatedProducts; // ✅ new
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}