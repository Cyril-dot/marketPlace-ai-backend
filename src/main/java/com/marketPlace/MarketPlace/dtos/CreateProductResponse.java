// ─── Create Product Response ──────────────────────────────────────────────────

package com.marketPlace.MarketPlace.dtos;

import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Data
@Builder
public class CreateProductResponse {
    private UUID id;
    private String name;
    private BigDecimal price;
    private String brand;
    private Integer stock;
    private String productStatus;
    private CategoryResponse category;
    private List<ProductImageResponse> images;
    private LocalDateTime createdAt;
}