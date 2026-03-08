package com.marketPlace.MarketPlace.entity.Repo;

import com.marketPlace.MarketPlace.entity.Delivery;
import com.marketPlace.MarketPlace.entity.DeliveryStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DeliveryRepo extends JpaRepository<Delivery, UUID> {

    Optional<Delivery> findByOrderId(UUID orderId);
    boolean existsByOrderId(UUID orderId);

    List<Delivery> findByUserId(UUID userId);
    List<Delivery> findByUserIdAndDeliveryStatus(UUID userId, DeliveryStatus status);

    List<Delivery> findByDeliveryStatus(DeliveryStatus status);

    Optional<Delivery> findByTrackingNumber(String trackingNumber);

    // Seller: find deliveries for products belonging to their orders
    @Query("""
            SELECT d FROM Delivery d
            JOIN d.order o
            JOIN o.orderItems oi
            WHERE oi.product.seller.id = :sellerId
            ORDER BY d.requestedAt DESC
            """)
    List<Delivery> findDeliveriesBySellerId(UUID sellerId);

    @Query("""
            SELECT d FROM Delivery d
            JOIN d.order o
            JOIN o.orderItems oi
            WHERE oi.product.seller.id = :sellerId
            AND d.deliveryStatus = :status
            ORDER BY d.requestedAt DESC
            """)
    List<Delivery> findDeliveriesBySellerIdAndStatus(UUID sellerId, DeliveryStatus status);

    // Deliveries in date range
    List<Delivery> findByRequestedAtBetweenOrderByRequestedAtDesc(
            LocalDateTime from, LocalDateTime to);

    // Update status
    @Modifying
    @Transactional
    @Query("UPDATE Delivery d SET d.deliveryStatus = :status, d.updatedAt = :updatedAt WHERE d.id = :id")
    void updateDeliveryStatus(UUID id, DeliveryStatus status, LocalDateTime updatedAt);

    long countByDeliveryStatus(DeliveryStatus status);
}