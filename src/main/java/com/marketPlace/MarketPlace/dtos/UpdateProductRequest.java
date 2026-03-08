// ─── Update Product Request ───────────────────────────────────────────────────

package com.marketPlace.MarketPlace.dtos;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@Data
public class UpdateProductRequest {

    private String name;

    @DecimalMin(value = "0.0", inclusive = false, message = "Price must be greater than 0")
    private BigDecimal price;

    private String productDescription;

    private Boolean isDiscounted;

    @DecimalMin(value = "0.0", inclusive = false, message = "Discount price must be greater than 0")
    private BigDecimal discountPrice;

    @Min(value = 0, message = "Stock cannot be negative")
    private Integer stock;

    private String brand;

    private UUID categoryId;

    private List<Long> imageIdsToDelete; // IDs of images to remove
}