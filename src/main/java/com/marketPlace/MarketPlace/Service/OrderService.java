package com.marketPlace.MarketPlace.Service;

import com.marketPlace.MarketPlace.dtos.*;
import com.marketPlace.MarketPlace.entity.*;
import com.marketPlace.MarketPlace.entity.Enums.OrderStatus;
import com.marketPlace.MarketPlace.entity.Repo.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrderService {

    private final OrderRepo         orderRepo;
    private final OrderItemRepo     orderItemRepo;
    private final UserRepo          userRepo;
    private final ProductRepo       productRepo;
    private final CartRepo         cartRepo;

    // ═══════════════════════════════════════════════════════════
    // USER — PLACE ORDER
    // ═══════════════════════════════════════════════════════════

    @Transactional
    public OrderResponse placeOrder(UUID userId, String deliveryAddress, String notes) {
        User user = userRepo.findById(userId)
                .orElseThrow(() -> new RuntimeException("User not found: " + userId));

        log.info("Placing order for user [{}]", user.getEmail());

        // Pull from cart — assumes CartRepo is injected; simplified here
        List<Cart> cartItems = cartRepo.findByUserId(userId);
        if (cartItems.isEmpty()) {
            throw new RuntimeException("Cart is empty");
        }

        // Build order
        Order order = Order.builder()
                .user(user)
                .orderStatus(OrderStatus.PENDING)
                .deliveryAddress(deliveryAddress)
                .notes(notes)
                .build();

        Order savedOrder = orderRepo.save(order);

        // Build order items + calculate total
        List<OrderItem> items = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;

        for (Cart cart : cartItems) {
            Product product = cart.getProduct();

            if (product.getStock() < cart.getQuantity()) {
                throw new RuntimeException("Insufficient stock for: " + product.getName());
            }

            BigDecimal unitPrice = product.isDiscounted()
                    ? product.getDiscountPrice() : product.getPrice();
            BigDecimal subTotal = unitPrice.multiply(BigDecimal.valueOf(cart.getQuantity()));

            items.add(OrderItem.builder()
                    .order(savedOrder)
                    .product(product)
                    .quantity(cart.getQuantity())
                    .unitPrice(unitPrice)
                    .subTotal(subTotal)
                    .build());

            // Deduct stock
            product.setStock(product.getStock() - cart.getQuantity());
            productRepo.save(product);

            total = total.add(subTotal);
        }

        orderItemRepo.saveAll(items);
        savedOrder.setTotal(total);
        savedOrder.setOrderItems(items);
        orderRepo.save(savedOrder);

        // Clear cart
        cartRepo.deleteByUserId(userId);

        log.info("Order placed: [{}] for user [{}] — total: {}", savedOrder.getId(), user.getEmail(), total);
        return mapToOrderResponse(savedOrder);
    }

    // ═══════════════════════════════════════════════════════════
    // USER — VIEW ORDERS
    // ═══════════════════════════════════════════════════════════

    public List<OrderResponse> getUserOrders(UUID userId) {
        log.info("Fetching orders for user [{}]", userId);
        return orderRepo.findByUserIdOrderByCreatedAtDesc(userId)
                .stream().map(this::mapToOrderResponse)
                .collect(Collectors.toList());
    }

    public OrderResponse getOrderDetails(UUID orderId, UUID userId) {
        Order order = orderRepo.findByIdAndUserId(orderId, userId)
                .orElseThrow(() -> new RuntimeException("Order not found: " + orderId));
        log.info("Fetching order details [{}] for user [{}]", orderId, userId);
        return mapToOrderResponse(order);
    }

    public List<OrderResponse> getUserOrdersByStatus(UUID userId, OrderStatus status) {
        log.info("Fetching [{}] orders for user [{}]", status, userId);
        return orderRepo.findByUserIdAndOrderStatus(userId, status)
                .stream().map(this::mapToOrderResponse)
                .collect(Collectors.toList());
    }

    // ═══════════════════════════════════════════════════════════
    // ADMIN — STATUS MANAGEMENT
    // ═══════════════════════════════════════════════════════════

    @Transactional
    public OrderResponse updateOrderStatus(UUID orderId, OrderStatus newStatus) {
        Order order = findOrderById(orderId);
        OrderStatus oldStatus = order.getOrderStatus();

        if (oldStatus == OrderStatus.CANCELLED) {
            throw new RuntimeException("Cannot update a cancelled order");
        }
        if (oldStatus == OrderStatus.DELIVERED && newStatus != OrderStatus.CANCELLED) {
            throw new RuntimeException("Order already delivered");
        }

        orderRepo.updateOrderStatus(orderId, newStatus, LocalDateTime.now());
        order.setOrderStatus(newStatus);

        log.info("[ADMIN] Order [{}] status: {} → {}", orderId, oldStatus, newStatus);
        return mapToOrderResponse(order);
    }

    @Transactional
    public OrderResponse cancelOrder(UUID orderId) {
        Order order = findOrderById(orderId);

        if (order.getOrderStatus() == OrderStatus.DELIVERED) {
            throw new RuntimeException("Cannot cancel a delivered order");
        }
        if (order.getOrderStatus() == OrderStatus.CANCELLED) {
            throw new RuntimeException("Order is already cancelled");
        }

        orderRepo.updateOrderStatus(orderId, OrderStatus.CANCELLED, LocalDateTime.now());
        order.setOrderStatus(OrderStatus.CANCELLED);

        log.warn("[ADMIN] Order [{}] cancelled", orderId);
        return mapToOrderResponse(order);
    }

    // ═══════════════════════════════════════════════════════════
    // ADMIN — VIEW ALL ORDERS
    // ═══════════════════════════════════════════════════════════

    public List<OrderResponse> getAllOrders() {
        log.info("[ADMIN] Fetching all orders");
        return orderRepo.findAll().stream()
                .map(this::mapToOrderResponse)
                .collect(Collectors.toList());
    }

    public List<OrderResponse> getOrdersByStatus(OrderStatus status) {
        log.info("[ADMIN] Fetching orders by status [{}]", status);
        return orderRepo.findByOrderStatus(status)
                .stream().map(this::mapToOrderResponse)
                .collect(Collectors.toList());
    }

    public List<OrderResponse> getOrdersToday() {
        LocalDateTime start = LocalDateTime.now().truncatedTo(ChronoUnit.DAYS);
        return getOrdersByDateRange(start, start.plusDays(1));
    }

    public List<OrderResponse> getOrdersThisWeek() {
        return getOrdersByDateRange(LocalDateTime.now().minusDays(7), LocalDateTime.now());
    }

    public List<OrderResponse> getOrdersThisMonth() {
        LocalDateTime start = LocalDateTime.now().withDayOfMonth(1).truncatedTo(ChronoUnit.DAYS);
        return getOrdersByDateRange(start, LocalDateTime.now());
    }

    public List<OrderResponse> getOrdersByDateRange(LocalDateTime from, LocalDateTime to) {
        log.info("[ADMIN] Fetching orders from {} to {}", from.toLocalDate(), to.toLocalDate());
        return orderRepo.findOrdersByDateRange(from, to)
                .stream().map(this::mapToOrderResponse)
                .collect(Collectors.toList());
    }

    // ═══════════════════════════════════════════════════════════
    // ADMIN — DASHBOARD SUMMARY
    // ═══════════════════════════════════════════════════════════

    public Map<String, Object> getOrderSummary() {
        log.info("[ADMIN] Generating order summary");
        List<Order> all = orderRepo.findAll();

        BigDecimal totalRevenue = all.stream()
                .filter(o -> o.getOrderStatus() != OrderStatus.CANCELLED)
                .map(Order::getTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal weekRevenue = orderRepo
                .findOrdersByDateRange(LocalDateTime.now().minusDays(7), LocalDateTime.now())
                .stream()
                .filter(o -> o.getOrderStatus() != OrderStatus.CANCELLED)
                .map(Order::getTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("totalOrders",     all.size());
        summary.put("pending",         countByStatus(all, OrderStatus.PENDING));
        summary.put("confirmed",       countByStatus(all, OrderStatus.CONFIRMED));
        summary.put("shipped",         countByStatus(all, OrderStatus.SHIPPED));
        summary.put("delivered",       countByStatus(all, OrderStatus.DELIVERED));
        summary.put("cancelled",       countByStatus(all, OrderStatus.CANCELLED));
        summary.put("totalRevenue",    totalRevenue);
        summary.put("revenueThisWeek", weekRevenue);

        log.info("[ADMIN] Order summary: {}", summary);
        return summary;
    }

    public Map<String, Long> getOrderCountPerDayLastWeek() {
        LocalDateTime weekAgo = LocalDateTime.now().minusDays(7);
        return orderRepo.findOrdersByDateRange(weekAgo, LocalDateTime.now())
                .stream()
                .collect(Collectors.groupingBy(
                        o -> o.getCreatedAt().toLocalDate().toString(),
                        Collectors.counting()
                ));
    }

    // ═══════════════════════════════════════════════════════════
    // SELLER — VIEW THEIR ORDERS
    // ═══════════════════════════════════════════════════════════

    public List<OrderResponse> getSellerOrders(UUID sellerId) {
        log.info("Fetching orders for seller [{}]", sellerId);
        return orderRepo.findOrdersBySellerId(sellerId)
                .stream().map(this::mapToOrderResponse)
                .collect(Collectors.toList());
    }

    public List<OrderResponse> getSellerOrdersByStatus(UUID sellerId, OrderStatus status) {
        log.info("Fetching [{}] orders for seller [{}]", status, sellerId);
        return orderRepo.findOrdersBySellerIdAndStatus(sellerId, status)
                .stream().map(this::mapToOrderResponse)
                .collect(Collectors.toList());
    }

    // ═══════════════════════════════════════════════════════════
    // PRIVATE HELPERS
    // ═══════════════════════════════════════════════════════════

    private Order findOrderById(UUID orderId) {
        return orderRepo.findById(orderId)
                .orElseThrow(() -> {
                    log.error("Order not found: {}", orderId);
                    return new RuntimeException("Order not found: " + orderId);
                });
    }

    private long countByStatus(List<Order> orders, OrderStatus status) {
        return orders.stream().filter(o -> o.getOrderStatus() == status).count();
    }

    private OrderItemResponse mapToOrderItemResponse(OrderItem item) {
        String primaryImage = item.getProduct().getImages().stream()
                .filter(img -> img.getDisplayOrder() == 0)
                .findFirst()
                .map(ProductImage::getImageUrl)
                .orElse(null);

        return OrderItemResponse.builder()
                .id(item.getId())
                .productId(item.getProduct().getId())
                .productName(item.getProduct().getName())
                .primaryImageUrl(primaryImage)
                .quantity(item.getQuantity())
                .unitPrice(item.getUnitPrice())
                .subTotal(item.getSubTotal())
                .orderedAt(item.getOrderedAt())
                .build();
    }

    private OrderResponse mapToOrderResponse(Order order) {
        return OrderResponse.builder()
                .orderId(order.getId())
                .customerName(order.getUser().getFullName())
                .customerEmail(order.getUser().getEmail())
                .orderStatus(order.getOrderStatus().name())
                .total(order.getTotal())
                .deliveryAddress(order.getDeliveryAddress())
                .notes(order.getNotes())
                .orderItems(order.getOrderItems().stream()
                        .map(this::mapToOrderItemResponse)
                        .collect(Collectors.toList()))
                .createdAt(order.getCreatedAt())
                .updatedAt(order.getUpdatedAt())
                .build();
    }
}