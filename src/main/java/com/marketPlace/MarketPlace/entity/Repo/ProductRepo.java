package com.marketPlace.MarketPlace.entity.Repo;

import com.marketPlace.MarketPlace.entity.Product;
import com.marketPlace.MarketPlace.entity.Enums.ProductStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProductRepo extends JpaRepository<Product, UUID> {

    // --- Seller queries ---
    List<Product> findBySellerId(UUID sellerId);
    List<Product> findBySellerIdAndProductStatus(UUID sellerId, ProductStatus status);
    long countBySellerId(UUID sellerId);

    // --- Search & discovery ---
    List<Product> findByNameContainingIgnoreCase(String keyword);
    List<Product> findByBrandIgnoreCase(String brand);
    List<Product> findByBrandIgnoreCaseAndProductStatus(String brand, ProductStatus status);

    // --- Status filtering ---
    List<Product> findByProductStatus(ProductStatus status);
    Optional<Product> findByIdAndProductStatus(UUID id, ProductStatus status);

    // --- Price range filtering ---
    List<Product> findByPriceBetweenAndProductStatus(BigDecimal min, BigDecimal max, ProductStatus status);

    // --- Discount filtering ---
    List<Product> findByIsDiscountedTrueAndProductStatus(ProductStatus status);

    // --- Stock management ---
    List<Product> findByStockLessThanEqual(Integer threshold);
    List<Product> findByStockEquals(Integer stock); // stock = 0 for out of stock

    // --- Trending / popularity ---
    List<Product> findTop10ByProductStatusOrderByViewsCountDesc(ProductStatus status);

    // --- Increment view count ---
    @Modifying
    @Transactional
    @Query("UPDATE Product p SET p.viewsCount = p.viewsCount + 1 WHERE p.id = :id")
    void incrementViewCount(UUID id);

    // --- Full search with filters ---
    @Query("""
            SELECT p FROM Product p
            WHERE (:keyword IS NULL OR LOWER(p.name) LIKE LOWER(CONCAT('%', :keyword, '%')))
            AND (:brand IS NULL OR LOWER(p.brand) = LOWER(:brand))
            AND (:minPrice IS NULL OR p.price >= :minPrice)
            AND (:maxPrice IS NULL OR p.price <= :maxPrice)
            AND (:status IS NULL OR p.productStatus = :status)
            ORDER BY p.createdAt DESC
            """)
    List<Product> searchProducts(String keyword, String brand,
                                 BigDecimal minPrice, BigDecimal maxPrice,
                                 ProductStatus status);

    // --- Seller revenue helper ---
    @Query("SELECT SUM(p.price * p.stock) FROM Product p WHERE p.seller.id = :sellerId")
    BigDecimal calculateInventoryValueBySeller(UUID sellerId);


    @Query("""
        SELECT DISTINCT p FROM Product p
        LEFT JOIN p.seller s
        LEFT JOIN ProductCategory pc ON pc.product.id = p.id
        WHERE p.productStatus = 'ACTIVE'
        AND (
            LOWER(p.name)               LIKE LOWER(CONCAT('%', :keyword, '%'))
            OR LOWER(p.brand)           LIKE LOWER(CONCAT('%', :keyword, '%'))
            OR LOWER(p.productDescription) LIKE LOWER(CONCAT('%', :keyword, '%'))
            OR LOWER(s.storeName)       LIKE LOWER(CONCAT('%', :keyword, '%'))
            OR LOWER(s.location)        LIKE LOWER(CONCAT('%', :keyword, '%'))
            OR LOWER(pc.name)           LIKE LOWER(CONCAT('%', :keyword, '%'))
            OR LOWER(pc.slug)           LIKE LOWER(CONCAT('%', :keyword, '%'))
        )
        ORDER BY p.viewsCount DESC
        """)
    List<Product> globalSearch(String keyword);


}