package com.marketPlace.MarketPlace.controller;

import com.marketPlace.MarketPlace.Config.Security.AdminPrincipal;
import com.marketPlace.MarketPlace.Config.Security.UserPrincipal;
import com.marketPlace.MarketPlace.Service.ChatService;
import com.marketPlace.MarketPlace.dtos.*;
import com.marketPlace.MarketPlace.entity.Enums.SenderType;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/chat")
@RequiredArgsConstructor
public class ChatController {

    private final ChatService chatService;

    // ═══════════════════════════════════════════════════════════
    // START CONVERSATION
    // POST /api/v1/chat/conversations
    // ═══════════════════════════════════════════════════════════

    @PostMapping("/conversations")
    @PreAuthorize("hasRole('USER')")
    public ResponseEntity<ConversationResponse> startConversation(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestBody StartConversationRequest request
    ) {
        UUID userId = principal.getUserId();
        ConversationResponse response = chatService.startConversation(userId, request);
        return ResponseEntity.ok(response);
    }

    // ═══════════════════════════════════════════════════════════
    // USER SENDS MESSAGE
    // POST /api/v1/chat/conversations/{conversationId}/message
    // ═══════════════════════════════════════════════════════════

    @PostMapping("/conversations/{conversationId}/message")
    @PreAuthorize("hasRole('USER')")
    public ResponseEntity<MessageResponse> userSendMessage(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable UUID conversationId,
            @RequestBody SendMessageRequest request
    ) {
        UUID userId = principal.getUserId();
        MessageResponse response = chatService.userSendMessage(userId, conversationId, request);
        return ResponseEntity.ok(response);
    }

    // ═══════════════════════════════════════════════════════════
    // SELLER SENDS REPLY
    // POST /api/v1/chat/seller/conversations/{conversationId}/reply
    // ═══════════════════════════════════════════════════════════

    @PostMapping("/seller/conversations/{conversationId}/reply")
    @PreAuthorize("hasRole('SELLER')")
    public ResponseEntity<MessageResponse> sellerSendMessage(
            @AuthenticationPrincipal AdminPrincipal principal,
            @PathVariable UUID conversationId,
            @RequestBody SendMessageRequest request
    ) {
        UUID sellerId = principal.getSellerId();
        MessageResponse response = chatService.sellerSendMessage(sellerId, conversationId, request);
        return ResponseEntity.ok(response);
    }

    // ═══════════════════════════════════════════════════════════
    // GET SELLER INBOX
    // GET /api/v1/chat/seller/inbox
    // ═══════════════════════════════════════════════════════════

    @GetMapping("/seller/inbox")
    @PreAuthorize("hasRole('SELLER')")
    public ResponseEntity<List<SellerInboxResponse>> getSellerInbox(
            @AuthenticationPrincipal AdminPrincipal principal
    ) {
        UUID sellerId = principal.getSellerId();
        List<SellerInboxResponse> inbox = chatService.getSellerInbox(sellerId);
        return ResponseEntity.ok(inbox);
    }

    // ═══════════════════════════════════════════════════════════
    // GET FULL CHAT HISTORY
    // GET /api/v1/chat/conversations/{conversationId}/history
    // Accessible by both users and sellers
    // ═══════════════════════════════════════════════════════════

    @GetMapping("/conversations/{conversationId}/history")
    @PreAuthorize("hasAnyRole('USER', 'SELLER')")
    public ResponseEntity<ChatHistoryResponse> getChatHistory(
            @AuthenticationPrincipal Object principal,
            @PathVariable UUID conversationId
    ) {
        UUID viewerId = resolveId(principal);
        ChatHistoryResponse response = chatService.getChatHistory(conversationId, viewerId);
        return ResponseEntity.ok(response);
    }

    // ═══════════════════════════════════════════════════════════
    // GET USER CONVERSATIONS
    // GET /api/v1/chat/conversations
    // ═══════════════════════════════════════════════════════════

    @GetMapping("/conversations")
    @PreAuthorize("hasRole('USER')")
    public ResponseEntity<List<ConversationResponse>> getUserConversations(
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        UUID userId = principal.getUserId();
        List<ConversationResponse> response = chatService.getUserConversations(userId);
        return ResponseEntity.ok(response);
    }

    // GET /api/v1/chat/conversations/unread
    @GetMapping("/conversations/unread")
    @PreAuthorize("hasRole('USER')")
    public ResponseEntity<List<ConversationResponse>> getUserConversationsWithUnread(
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        UUID userId = principal.getUserId();
        List<ConversationResponse> response = chatService.getUserConversationsWithUnread(userId);
        return ResponseEntity.ok(response);
    }

    // ═══════════════════════════════════════════════════════════
    // GET SELLER CONVERSATIONS
    // GET /api/v1/chat/seller/conversations
    // ═══════════════════════════════════════════════════════════

    @GetMapping("/seller/conversations")
    @PreAuthorize("hasRole('SELLER')")
    public ResponseEntity<List<ConversationResponse>> getSellerConversations(
            @AuthenticationPrincipal AdminPrincipal principal
    ) {
        UUID sellerId = principal.getSellerId();
        List<ConversationResponse> response = chatService.getSellerConversations(sellerId);
        return ResponseEntity.ok(response);
    }

    // GET /api/v1/chat/seller/conversations/unread
    @GetMapping("/seller/conversations/unread")
    @PreAuthorize("hasRole('SELLER')")
    public ResponseEntity<List<ConversationResponse>> getSellerConversationsWithUnread(
            @AuthenticationPrincipal AdminPrincipal principal
    ) {
        UUID sellerId = principal.getSellerId();
        List<ConversationResponse> response = chatService.getSellerConversationsWithUnread(sellerId);
        return ResponseEntity.ok(response);
    }

    // ═══════════════════════════════════════════════════════════
    // UNREAD COUNTS
    // GET /api/v1/chat/unread-count
    // Accessible by both users and sellers
    // ═══════════════════════════════════════════════════════════

    @GetMapping("/unread-count")
    @PreAuthorize("hasAnyRole('USER', 'SELLER')")
    public ResponseEntity<Map<String, Long>> getUnreadCount(
            @AuthenticationPrincipal Object principal
    ) {
        long count;
        if (principal instanceof UserPrincipal userPrincipal) {
            count = chatService.getUnreadCountForUser(userPrincipal.getUserId());
        } else if (principal instanceof AdminPrincipal adminPrincipal) {
            count = chatService.getUnreadCountForSeller(adminPrincipal.getSellerId());
        } else {
            throw new RuntimeException("Unknown principal type");
        }
        return ResponseEntity.ok(Map.of("unreadCount", count));
    }

    // ═══════════════════════════════════════════════════════════
    // MARK AS READ
    // PATCH /api/v1/chat/conversations/{conversationId}/read
    // ═══════════════════════════════════════════════════════════

    @PatchMapping("/conversations/{conversationId}/read")
    @PreAuthorize("hasAnyRole('USER', 'SELLER')")
    public ResponseEntity<Map<String, String>> markAsRead(
            @AuthenticationPrincipal Object principal,
            @PathVariable UUID conversationId
    ) {
        SenderType readBy = principal instanceof AdminPrincipal
                ? SenderType.SELLER : SenderType.USER;

        chatService.markConversationAsRead(conversationId, readBy);
        return ResponseEntity.ok(Map.of("message", "Conversation marked as read"));
    }

    // ═══════════════════════════════════════════════════════════
    // DELETE CONVERSATION
    // DELETE /api/v1/chat/conversations/{conversationId}
    // ═══════════════════════════════════════════════════════════

    @DeleteMapping("/conversations/{conversationId}")
    @PreAuthorize("hasRole('USER')")
    public ResponseEntity<Map<String, String>> deleteConversation(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable UUID conversationId
    ) {
        UUID userId = principal.getUserId();
        chatService.deleteConversation(conversationId, userId);
        return ResponseEntity.ok(Map.of("message", "Conversation deleted successfully"));
    }

    // ═══════════════════════════════════════════════════════════
    // HELPER — resolve ID from either principal type
    // ═══════════════════════════════════════════════════════════

    private UUID resolveId(Object principal) {
        if (principal instanceof UserPrincipal userPrincipal) {
            return userPrincipal.getUserId();
        } else if (principal instanceof AdminPrincipal adminPrincipal) {
            return adminPrincipal.getSellerId();
        }
        throw new RuntimeException("Unknown principal type");
    }
}