package com.marketPlace.MarketPlace.entity.Repo;

import com.marketPlace.MarketPlace.entity.Order;
import com.marketPlace.MarketPlace.entity.Enums.OrderStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OrderRepo extends JpaRepository<Order, UUID> {

    // --- User order history ---
    List<Order> findByUserId(UUID userId);
    List<Order> findByUserIdOrderByCreatedAtDesc(UUID userId);
    List<Order> findByUserIdAndOrderStatus(UUID userId, OrderStatus status);
    Optional<Order> findByIdAndUserId(UUID orderId, UUID userId);
    long countByUserId(UUID userId);

    // --- Status management ---
    List<Order> findByOrderStatus(OrderStatus status);
    long countByOrderStatus(OrderStatus status);

    // --- Update order status ---
    @Modifying
    @Transactional
    @Query("UPDATE Order o SET o.orderStatus = :status, o.updatedAt = :updatedAt WHERE o.id = :orderId")
    void updateOrderStatus(UUID orderId, OrderStatus status, LocalDateTime updatedAt);

    // --- Revenue analytics ---
    @Query("SELECT SUM(o.total) FROM Order o WHERE o.orderStatus = :status")
    BigDecimal calculateTotalRevenueByStatus(OrderStatus status);

    @Query("""
            SELECT SUM(o.total) FROM Order o
            WHERE o.orderStatus = :status
            AND o.createdAt BETWEEN :from AND :to
            """)
    BigDecimal calculateRevenueByStatusAndDateRange(OrderStatus status,
                                                    LocalDateTime from,
                                                    LocalDateTime to);

    // --- Admin: orders within date range ---
    @Query("SELECT o FROM Order o WHERE o.createdAt BETWEEN :from AND :to ORDER BY o.createdAt DESC")
    List<Order> findOrdersByDateRange(LocalDateTime from, LocalDateTime to);

    // --- Admin: orders by status within date range ---
    @Query("""
            SELECT o FROM Order o
            WHERE o.orderStatus = :status
            AND o.createdAt BETWEEN :from AND :to
            ORDER BY o.createdAt DESC
            """)
    List<Order> findOrdersByStatusAndDateRange(OrderStatus status,
                                               LocalDateTime from,
                                               LocalDateTime to);

    // --- Seller: orders containing their products ---
    @Query("""
            SELECT DISTINCT o FROM Order o
            JOIN o.orderItems oi
            WHERE oi.product.seller.id = :sellerId
            ORDER BY o.createdAt DESC
            """)
    List<Order> findOrdersBySellerId(UUID sellerId);

    // --- Seller: orders by status ---
    @Query("""
            SELECT DISTINCT o FROM Order o
            JOIN o.orderItems oi
            WHERE oi.product.seller.id = :sellerId
            AND o.orderStatus = :status
            ORDER BY o.createdAt DESC
            """)
    List<Order> findOrdersBySellerIdAndStatus(UUID sellerId, OrderStatus status);

    // --- Platform stats ---
    @Query("SELECT COUNT(o) FROM Order o WHERE o.createdAt BETWEEN :from AND :to")
    long countOrdersInDateRange(LocalDateTime from, LocalDateTime to);

    @Query("SELECT AVG(o.total) FROM Order o WHERE o.orderStatus = :status")
    BigDecimal calculateAverageOrderValue(OrderStatus status);
}