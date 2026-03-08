// ─── Updated MessageResponse — add isProductCard flag ────────────────────────

package com.marketPlace.MarketPlace.dtos;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.UUID;

@Data
@Builder
public class MessageResponse {
    private UUID id;
    private UUID conversationId;
    private String senderType;
    private String senderName;
    private String content;
    private boolean isProductCard; // frontend renders card UI if true
    private String productImageUrl;
    private boolean isRead;
    private LocalDateTime createdAt;
    private LocalDateTime repliedAt;
}