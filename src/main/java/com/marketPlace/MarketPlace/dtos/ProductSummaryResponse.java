// ─── Product Summary Response (for listings/feeds) ────────────────────────────

package com.marketPlace.MarketPlace.dtos;

import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.util.UUID;

@Data
@Builder
public class ProductSummaryResponse {
    private UUID id;
    private String name;
    private BigDecimal price;
    private boolean isDiscounted;
    private BigDecimal discountPrice;
    private String brand;
    private String productStatus;
    private Integer stock;
    private Integer viewsCount;
    private String primaryImageUrl;   // displayOrder = 0 only
    private String categoryName;
    private String categorySlug;
}