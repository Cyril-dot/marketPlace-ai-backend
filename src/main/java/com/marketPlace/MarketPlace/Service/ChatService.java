package com.marketPlace.MarketPlace.Service;

import com.marketPlace.MarketPlace.dtos.*;
import com.marketPlace.MarketPlace.entity.*;
import com.marketPlace.MarketPlace.entity.Enums.ChatType;
import com.marketPlace.MarketPlace.entity.Enums.SenderType;
import com.marketPlace.MarketPlace.entity.Repo.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class ChatService {

    private final ConversationsRepo     conversationsRepo;
    private final MessageRepo           messageRepo;
    private final ProductRepo           productRepo;
    private final UserRepo              userRepo;
    private final SellerRepo            sellerRepo;
    private final ProductImageRepo      productImageRepo;
    private final SimpMessagingTemplate messagingTemplate;

    // ═══════════════════════════════════════════════════════════
    // START CONVERSATION
    // ═══════════════════════════════════════════════════════════

    @Transactional
    public ConversationResponse startConversation(UUID userId, StartConversationRequest request) {
        User user = userRepo.findById(userId)
                .orElseThrow(() -> new RuntimeException("User not found: " + userId));

        Product product = productRepo.findById(request.getProductId())
                .orElseThrow(() -> new RuntimeException("Product not found: " + request.getProductId()));

        Seller seller = product.getSeller();
        if (seller == null) throw new RuntimeException("Product has no seller assigned");

        log.info("User [{}] starting conversation about product [{}]",
                user.getEmail(), product.getName());

        return conversationsRepo.findByUserIdAndSellerIdAndProductId(
                        userId, seller.getId(), request.getProductId())
                .map(existing -> {
                    log.info("Existing conversation found: [{}]", existing.getId());
                    return mapToConversationResponse(existing);
                })
                .orElseGet(() -> {
                    // ── Create conversation ──────────────────────────────
                    Conversations conversation = Conversations.builder()
                            .user(user)
                            .product(product)
                            .seller(seller)
                            .chatType(ChatType.BUYER_SELLER)
                            .build();

                    Conversations saved = conversationsRepo.save(conversation);

                    // ── Save product card as first message in DB ─────────
                    Message productCardMessage = Message.builder()
                            .conversations(saved)
                            .user(user)
                            .senderType(SenderType.USER)
                            .content(buildProductCardContent(product))
                            .build();

                    messageRepo.save(productCardMessage);

                    // ── Push product card to seller via WebSocket ────────
                    // Seller sees the product card instantly in their inbox
                    ProductCardPayload productCard = buildProductCardPayload(product, saved, user);

                    messagingTemplate.convertAndSend(
                            "/topic/seller/" + seller.getId() + "/inbox",
                            productCard
                    );

                    log.info("New conversation [{}] started — product: [{}] pushed to seller [{}]",
                            saved.getId(), product.getName(), seller.getStoreName());

                    return mapToConversationResponse(saved);
                });
    }

    // ═══════════════════════════════════════════════════════════
    // USER SENDS MESSAGE
    // ═══════════════════════════════════════════════════════════

    @Transactional
    public MessageResponse userSendMessage(UUID userId,
                                           UUID conversationId,
                                           SendMessageRequest request) {
        Conversations conversation = findConversationById(conversationId);

        if (!conversation.getUser().getId().equals(userId)) {
            log.warn("Unauthorized message attempt — user [{}] on conversation [{}]",
                    userId, conversationId);
            throw new RuntimeException("Unauthorized: this conversation does not belong to you");
        }

        Message message = Message.builder()
                .conversations(conversation)
                .user(conversation.getUser())
                .senderType(SenderType.USER)
                .content(request.getContent())
                .productImage(request.getProductImageId() != null
                        ? resolveProductImage(request.getProductImageId()) : null)
                .build();

        Message saved = messageRepo.save(message);
        MessageResponse response = mapToMessageResponse(saved);

        // ── Push to seller's conversation topic ──────────────────
        // Seller receives this in the open conversation window
        messagingTemplate.convertAndSend(
                "/topic/seller/" + conversation.getSeller().getId()
                        + "/conversation/" + conversationId,
                response
        );

        // ── Also update seller's inbox with latest message preview ─
        messagingTemplate.convertAndSend(
                "/topic/seller/" + conversation.getSeller().getId() + "/inbox/update",
                buildInboxUpdate(conversation, saved)
        );

        log.info("User [{}] sent message in conversation [{}]",
                conversation.getUser().getEmail(), conversationId);
        return response;
    }

    // ═══════════════════════════════════════════════════════════
    // SELLER SENDS REPLY
    // ═══════════════════════════════════════════════════════════

    @Transactional
    public MessageResponse sellerSendMessage(UUID sellerId,
                                             UUID conversationId,
                                             SendMessageRequest request) {
        Conversations conversation = findConversationById(conversationId);

        if (!conversation.getSeller().getId().equals(sellerId)) {
            log.warn("Unauthorized reply attempt — seller [{}] on conversation [{}]",
                    sellerId, conversationId);
            throw new RuntimeException("Unauthorized: this conversation does not belong to your store");
        }

        Seller seller = sellerRepo.findById(sellerId)
                .orElseThrow(() -> new RuntimeException("Seller not found: " + sellerId));

        Message message = Message.builder()
                .conversations(conversation)
                .user(conversation.getUser())
                .senderType(SenderType.SELLER)
                .content(request.getContent())
                .repliedAt(LocalDateTime.now())
                .productImage(request.getProductImageId() != null
                        ? resolveProductImage(request.getProductImageId()) : null)
                .build();

        Message saved = messageRepo.save(message);
        MessageResponse response = mapToMessageResponse(saved);

        // ── Push to user's conversation topic ────────────────────
        messagingTemplate.convertAndSend(
                "/topic/user/" + conversation.getUser().getId()
                        + "/conversation/" + conversationId,
                response
        );

        // ── Also update user's inbox with latest message preview ──
        messagingTemplate.convertAndSend(
                "/topic/user/" + conversation.getUser().getId() + "/inbox/update",
                buildInboxUpdate(conversation, saved)
        );

        log.info("Seller [{}] replied in conversation [{}]",
                seller.getStoreName(), conversationId);
        return response;
    }

    // ═══════════════════════════════════════════════════════════
    // GET SELLER INBOX
    // Seller calls this on app load to get all conversations
    // Each conversation shows: product card + last message + unread count
    // ═══════════════════════════════════════════════════════════

    public List<SellerInboxResponse> getSellerInbox(UUID sellerId) {
        log.info("Loading inbox for seller [{}]", sellerId);

        return conversationsRepo.findBySellerIdOrderByCreatedAtDesc(sellerId)
                .stream()
                .map(c -> {
                    // Get the product card (first message)
                    Message firstMessage = messageRepo
                            .findByConversationsIdOrderByCreatedAtAsc(c.getId())
                            .stream().findFirst().orElse(null);

                    // Get the latest message for preview
                    Message lastMessage = messageRepo.findLatestMessage(c.getId());

                    // Get unread count
                    long unread = messageRepo.countByConversationsIdAndIsReadFalse(c.getId());

                    return mapToSellerInboxResponse(c, firstMessage, lastMessage, unread);
                })
                .collect(Collectors.toList());
    }

    // ═══════════════════════════════════════════════════════════
    // GET FULL CHAT HISTORY
    // Seller opens a conversation — loads all messages
    // First message is always the product card
    // ═══════════════════════════════════════════════════════════

    public ChatHistoryResponse getChatHistory(UUID conversationId, UUID viewerId) {
        Conversations conversation = findConversationById(conversationId);

        log.info("Fetching chat history for conversation [{}]", conversationId);

        // Mark messages as read when conversation is opened
        boolean isSeller = conversation.getSeller().getId().equals(viewerId);
        if (isSeller) {
            messageRepo.markAsReadBySenderType(conversationId, SenderType.USER);
            log.info("Seller opened conversation [{}] — marked user messages as read", conversationId);
        } else {
            messageRepo.markAsReadBySenderType(conversationId, SenderType.SELLER);
            log.info("User opened conversation [{}] — marked seller messages as read", conversationId);
        }

        List<MessageResponse> messages = messageRepo
                .findByConversationsIdOrderByCreatedAtAsc(conversationId)
                .stream()
                .map(this::mapToMessageResponse)
                .collect(Collectors.toList());

        // Build the product card header shown at top of chat
        ProductCardPayload productCard = conversation.getProduct() != null
                ? buildProductCardPayload(
                conversation.getProduct(), conversation, conversation.getUser())
                : null;

        return ChatHistoryResponse.builder()
                .conversationId(conversationId)
                .productCard(productCard)
                .messages(messages)
                .totalMessages(messages.size())
                .build();
    }

    // ═══════════════════════════════════════════════════════════
    // GET USER CONVERSATIONS
    // ═══════════════════════════════════════════════════════════

    public List<ConversationResponse> getUserConversations(UUID userId) {
        log.info("Fetching conversations for user [{}]", userId);
        return conversationsRepo.findByUserIdOrderByCreatedAtDesc(userId)
                .stream().map(this::mapToConversationResponse)
                .collect(Collectors.toList());
    }

    public List<ConversationResponse> getUserConversationsWithUnread(UUID userId) {
        return conversationsRepo.findUserConversationsWithUnreadMessages(userId)
                .stream().map(this::mapToConversationResponse)
                .collect(Collectors.toList());
    }

    // ═══════════════════════════════════════════════════════════
    // GET SELLER CONVERSATIONS
    // ═══════════════════════════════════════════════════════════

    public List<ConversationResponse> getSellerConversations(UUID sellerId) {
        return conversationsRepo.findBySellerIdOrderByCreatedAtDesc(sellerId)
                .stream().map(this::mapToConversationResponse)
                .collect(Collectors.toList());
    }

    public List<ConversationResponse> getSellerConversationsWithUnread(UUID sellerId) {
        return conversationsRepo.findSellerConversationsWithUnreadMessages(sellerId)
                .stream().map(this::mapToConversationResponse)
                .collect(Collectors.toList());
    }

    // ═══════════════════════════════════════════════════════════
    // UNREAD COUNTS
    // ═══════════════════════════════════════════════════════════

    public long getUnreadCountForUser(UUID userId) {
        return messageRepo.countByConversationsIdAndIsReadFalse(userId);
    }

    public long getUnreadCountForSeller(UUID sellerId) {
        return messageRepo.countUnreadMessagesForUser(sellerId, SenderType.SELLER);
    }

    // ═══════════════════════════════════════════════════════════
    // MARK AS READ
    // ═══════════════════════════════════════════════════════════

    @Transactional
    public void markConversationAsRead(UUID conversationId, SenderType readBy) {
        messageRepo.markAsReadBySenderType(conversationId, readBy);
        log.info("Conversation [{}] marked as read by [{}]", conversationId, readBy);
    }

    // ═══════════════════════════════════════════════════════════
    // DELETE CONVERSATION
    // ═══════════════════════════════════════════════════════════

    @Transactional
    public void deleteConversation(UUID conversationId, UUID userId) {
        Conversations conversation = findConversationById(conversationId);

        if (!conversation.getUser().getId().equals(userId)) {
            throw new RuntimeException("Unauthorized: cannot delete this conversation");
        }

        messageRepo.deleteByConversationsId(conversationId);
        conversationsRepo.delete(conversation);
        log.info("Conversation [{}] deleted by user [{}]", conversationId, userId);
    }

    // ═══════════════════════════════════════════════════════════
    // PRIVATE HELPERS
    // ═══════════════════════════════════════════════════════════

    private Conversations findConversationById(UUID id) {
        return conversationsRepo.findById(id)
                .orElseThrow(() -> {
                    log.error("Conversation not found: {}", id);
                    return new RuntimeException("Conversation not found: " + id);
                });
    }

    private ProductImage resolveProductImage(Long imageId) {
        return productImageRepo.findById(imageId)
                .orElseThrow(() -> new RuntimeException("Image not found: " + imageId));
    }

    // ── Builds the product card string saved as first message in DB ──
    private String buildProductCardContent(Product product) {
        String primaryImage = product.getImages().stream()
                .filter(img -> img.getDisplayOrder() == 0)
                .findFirst()
                .map(ProductImage::getImageUrl)
                .orElse("");

        // Frontend parses PRODUCT_CARD:: prefix to render card UI
        return "PRODUCT_CARD::%s::GHS %s::%s::%s".formatted(
                product.getName(),
                product.isDiscounted()
                        ? product.getDiscountPrice() : product.getPrice(),
                product.getProductDescription() != null
                        ? product.getProductDescription() : "No description",
                primaryImage
        );
    }

    // ── Builds structured product card payload pushed via WebSocket ──
    private ProductCardPayload buildProductCardPayload(Product product,
                                                       Conversations conversation,
                                                       User user) {
        String primaryImage = product.getImages().stream()
                .filter(img -> img.getDisplayOrder() == 0)
                .findFirst()
                .map(ProductImage::getImageUrl)
                .orElse(null);

        return ProductCardPayload.builder()
                .conversationId(conversation.getId())
                .productId(product.getId())
                .productName(product.getName())
                .productDescription(product.getProductDescription())
                .price(product.isDiscounted()
                        ? product.getDiscountPrice() : product.getPrice())
                .originalPrice(product.getPrice())
                .isDiscounted(product.isDiscounted())
                .primaryImageUrl(primaryImage)
                .brand(product.getBrand())
                .stock(product.getStock())
                .buyerName(user.getFullName())
                .buyerEmail(user.getEmail())
                .timestamp(LocalDateTime.now())
                .build();
    }

    // ── Builds inbox update pushed after every new message ───────────
    private InboxUpdatePayload buildInboxUpdate(Conversations conversation, Message lastMsg) {
        String primaryImage = conversation.getProduct() != null
                ? conversation.getProduct().getImages().stream()
                .filter(img -> img.getDisplayOrder() == 0)
                .findFirst()
                .map(ProductImage::getImageUrl)
                .orElse(null)
                : null;

        return InboxUpdatePayload.builder()
                .conversationId(conversation.getId())
                .productName(conversation.getProduct() != null
                        ? conversation.getProduct().getName() : null)
                .productImageUrl(primaryImage)
                .lastMessage(lastMsg.getContent())
                .lastMessageAt(lastMsg.getCreatedAt())
                .senderType(lastMsg.getSenderType().name())
                .build();
    }

    private SellerInboxResponse mapToSellerInboxResponse(Conversations c,
                                                         Message firstMessage,
                                                         Message lastMessage,
                                                         long unreadCount) {
        String primaryImage = c.getProduct() != null
                ? c.getProduct().getImages().stream()
                .filter(img -> img.getDisplayOrder() == 0)
                .findFirst()
                .map(ProductImage::getImageUrl)
                .orElse(null)
                : null;

        return SellerInboxResponse.builder()
                .conversationId(c.getId())
                // ── Product card shown as conversation title ──────────
                .productId(c.getProduct() != null ? c.getProduct().getId() : null)
                .productName(c.getProduct() != null ? c.getProduct().getName() : null)
                .productDescription(c.getProduct() != null
                        ? c.getProduct().getProductDescription() : null)
                .productPrice(c.getProduct() != null
                        ? (c.getProduct().isDiscounted()
                        ? c.getProduct().getDiscountPrice()
                        : c.getProduct().getPrice()) : null)
                .productImageUrl(primaryImage)
                .isDiscounted(c.getProduct() != null && c.getProduct().isDiscounted())
                // ── Buyer info ────────────────────────────────────────
                .buyerName(c.getUser().getFullName())
                .buyerEmail(c.getUser().getEmail())
                // ── Message preview ───────────────────────────────────
                .lastMessage(lastMessage != null ? lastMessage.getContent() : null)
                .lastMessageAt(lastMessage != null ? lastMessage.getCreatedAt() : null)
                .unreadCount(unreadCount)
                .chatType(c.getChatType().name())
                .createdAt(c.getCreatedAt())
                .build();
    }

    private ConversationResponse mapToConversationResponse(Conversations c) {
        Message lastMessage = messageRepo.findLatestMessage(c.getId());

        String primaryImage = c.getProduct() != null
                ? c.getProduct().getImages().stream()
                .filter(img -> img.getDisplayOrder() == 0)
                .findFirst()
                .map(ProductImage::getImageUrl)
                .orElse(null)
                : null;

        return ConversationResponse.builder()
                .id(c.getId())
                .userId(c.getUser().getId())
                .customerName(c.getUser().getFullName())
                .customerEmail(c.getUser().getEmail())
                .sellerId(c.getSeller().getId())
                .storeName(c.getSeller().getStoreName())
                .productId(c.getProduct() != null ? c.getProduct().getId() : null)
                .productName(c.getProduct() != null ? c.getProduct().getName() : null)
                .productImageUrl(primaryImage)
                .chatType(c.getChatType().name())
                .lastMessage(lastMessage != null ? lastMessage.getContent() : null)
                .lastMessageAt(lastMessage != null ? lastMessage.getCreatedAt() : null)
                .unreadCount(messageRepo.countByConversationsIdAndIsReadFalse(c.getId()))
                .createdAt(c.getCreatedAt())
                .build();
    }

    private MessageResponse mapToMessageResponse(Message m) {
        return MessageResponse.builder()
                .id(m.getId())
                .conversationId(m.getConversations().getId())
                .senderType(m.getSenderType().name())
                .senderName(m.getSenderType() == SenderType.USER
                        ? m.getUser().getFullName()
                        : m.getConversations().getSeller().getStoreName())
                .content(m.getContent())
                .isProductCard(m.getContent() != null
                        && m.getContent().startsWith("PRODUCT_CARD::"))
                .productImageUrl(m.getProductImage() != null
                        ? m.getProductImage().getImageUrl() : null)
                .isRead(m.isRead())
                .createdAt(m.getCreatedAt())
                .repliedAt(m.getRepliedAt())
                .build();
    }
}