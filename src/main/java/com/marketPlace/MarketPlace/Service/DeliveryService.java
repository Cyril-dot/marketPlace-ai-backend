package com.marketPlace.MarketPlace.Service;

import com.marketPlace.MarketPlace.dtos.*;
import com.marketPlace.MarketPlace.entity.*;
import com.marketPlace.MarketPlace.entity.DeliveryStatus; // ✅ correct import
import com.marketPlace.MarketPlace.entity.Enums.OrderStatus;
import com.marketPlace.MarketPlace.entity.Repo.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class DeliveryService {

    private final DeliveryRepo  deliveryRepo;
    private final OrderRepo     orderRepo;
    private final UserRepo      userRepo;

    @Transactional
    public DeliveryResponse requestDelivery(DeliveryRequest request, UUID userId) {
        User user = userRepo.findById(userId)
                .orElseThrow(() -> new RuntimeException("User not found: " + userId));

        Order order = orderRepo.findByIdAndUserId(request.getOrderId(), userId)
                .orElseThrow(() -> new RuntimeException("Order not found or does not belong to user"));

        if (order.getOrderStatus() == OrderStatus.CANCELLED) {
            throw new RuntimeException("Cannot request delivery for a cancelled order");
        }
        if (deliveryRepo.existsByOrderId(request.getOrderId())) {
            throw new RuntimeException("Delivery already requested for this order");
        }

        log.info("User [{}] requesting delivery for order [{}]", user.getEmail(), order.getId());

        Delivery delivery = Delivery.builder()
                .order(order)
                .user(user)
                .deliveryAddress(request.getDeliveryAddress())
                .recipientName(request.getRecipientName())
                .recipientPhone(request.getRecipientPhone())
                .deliveryNotes(request.getDeliveryNotes())
                .deliveryStatus(DeliveryStatus.REQUESTED)
                .trackingNumber(generateTrackingNumber())
                .estimatedDeliveryDate(LocalDateTime.now().plusDays(3))
                .build();

        Delivery saved = deliveryRepo.save(delivery);
        log.info("Delivery requested: tracking [{}] for order [{}]", saved.getTrackingNumber(), order.getId());
        return mapToDeliveryResponse(saved);
    }

    public List<DeliveryResponse> getUserDeliveries(UUID userId) {
        log.info("Fetching deliveries for user [{}]", userId);
        return deliveryRepo.findByUserId(userId)
                .stream().map(this::mapToDeliveryResponse)
                .collect(Collectors.toList());
    }

    public DeliveryResponse trackDelivery(String trackingNumber) {
        log.info("Tracking delivery: {}", trackingNumber);
        Delivery delivery = deliveryRepo.findByTrackingNumber(trackingNumber)
                .orElseThrow(() -> new RuntimeException("No delivery found for tracking: " + trackingNumber));
        return mapToDeliveryResponse(delivery);
    }

    public List<DeliveryResponse> getUserDeliveriesByStatus(UUID userId, DeliveryStatus status) {
        log.info("Fetching [{}] deliveries for user [{}]", status, userId);
        return deliveryRepo.findByUserIdAndDeliveryStatus(userId, status)
                .stream().map(this::mapToDeliveryResponse)
                .collect(Collectors.toList());
    }

    public List<DeliveryResponse> getSellerDeliveries(UUID sellerId) {
        log.info("Fetching deliveries for seller [{}]", sellerId);
        return deliveryRepo.findDeliveriesBySellerId(sellerId)
                .stream().map(this::mapToDeliveryResponse)
                .collect(Collectors.toList());
    }

    public List<DeliveryResponse> getSellerDeliveriesByStatus(UUID sellerId, DeliveryStatus status) {
        log.info("Fetching [{}] deliveries for seller [{}]", status, sellerId);
        return deliveryRepo.findDeliveriesBySellerIdAndStatus(sellerId, status)
                .stream().map(this::mapToDeliveryResponse)
                .collect(Collectors.toList());
    }

    public List<DeliveryResponse> getAllDeliveries() {
        log.info("[ADMIN] Fetching all deliveries");
        return deliveryRepo.findAll()
                .stream().map(this::mapToDeliveryResponse)
                .collect(Collectors.toList());
    }

    public List<DeliveryResponse> getDeliveriesByStatus(DeliveryStatus status) {
        log.info("[ADMIN] Fetching deliveries by status [{}]", status);
        return deliveryRepo.findByDeliveryStatus(status)
                .stream().map(this::mapToDeliveryResponse)
                .collect(Collectors.toList());
    }

    @Transactional
    public DeliveryResponse updateDeliveryStatus(UUID deliveryId, DeliveryStatus newStatus) {
        Delivery delivery = deliveryRepo.findById(deliveryId)
                .orElseThrow(() -> new RuntimeException("Delivery not found: " + deliveryId));

        DeliveryStatus oldStatus = delivery.getDeliveryStatus();

        if (oldStatus == DeliveryStatus.DELIVERED || oldStatus == DeliveryStatus.CANCELLED) {
            throw new RuntimeException("Cannot update a " + oldStatus.name() + " delivery");
        }

        deliveryRepo.updateDeliveryStatus(deliveryId, newStatus, LocalDateTime.now());
        delivery.setDeliveryStatus(newStatus);

        if (newStatus == DeliveryStatus.DELIVERED) {
            delivery.setDeliveredAt(LocalDateTime.now());
            deliveryRepo.save(delivery);
        }

        log.info("[ADMIN] Delivery [{}] status: {} → {}", deliveryId, oldStatus.name(), newStatus.name());
        return mapToDeliveryResponse(delivery);
    }

    @Transactional
    public DeliveryResponse cancelDelivery(UUID deliveryId, UUID userId) {
        Delivery delivery = deliveryRepo.findById(deliveryId)
                .orElseThrow(() -> new RuntimeException("Delivery not found: " + deliveryId));

        if (!delivery.getUser().getId().equals(userId)) {
            throw new RuntimeException("You do not have permission to cancel this delivery");
        }

        DeliveryStatus current = delivery.getDeliveryStatus();

        if (current == DeliveryStatus.SHIPPED
                || current == DeliveryStatus.OUT_FOR_DELIVERY
                || current == DeliveryStatus.DELIVERED) {
            throw new RuntimeException("Cannot cancel delivery at stage: " + current.name());
        }

        deliveryRepo.updateDeliveryStatus(deliveryId, DeliveryStatus.CANCELLED, LocalDateTime.now());
        delivery.setDeliveryStatus(DeliveryStatus.CANCELLED);

        log.warn("Delivery [{}] cancelled by user [{}]", deliveryId, userId);
        return mapToDeliveryResponse(delivery);
    }

    // ═══════════════════════════════════════════════════════════
    // PRIVATE HELPERS
    // ═══════════════════════════════════════════════════════════

    private String generateTrackingNumber() {
        return "MP-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }

    private DeliveryResponse mapToDeliveryResponse(Delivery delivery) {
        return DeliveryResponse.builder()
                .id(delivery.getId())
                .orderId(delivery.getOrder().getId())
                .customerName(delivery.getUser().getFullName())
                .customerEmail(delivery.getUser().getEmail())
                .deliveryAddress(delivery.getDeliveryAddress())
                .recipientName(delivery.getRecipientName())
                .recipientPhone(delivery.getRecipientPhone())
                .deliveryNotes(delivery.getDeliveryNotes())
                .deliveryStatus(delivery.getDeliveryStatus().name())
                .trackingNumber(delivery.getTrackingNumber())
                .requestedAt(delivery.getRequestedAt())
                .estimatedDeliveryDate(delivery.getEstimatedDeliveryDate())
                .deliveredAt(delivery.getDeliveredAt())
                .updatedAt(delivery.getUpdatedAt())
                .build();
    }
}