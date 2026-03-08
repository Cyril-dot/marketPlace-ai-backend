package com.marketPlace.MarketPlace.Service;

import com.marketPlace.MarketPlace.dtos.*;
import com.marketPlace.MarketPlace.entity.*;
import com.marketPlace.MarketPlace.entity.Enums.SessionType;
import com.marketPlace.MarketPlace.entity.Repo.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class AiMarketplaceService {

    private final AiSessionRepo         aiSessionRepo;
    private final ProductRepo           productRepo;
    private final TrendingProductsRepo  trendingProductsRepo;
    private final ImageSearchLogRepo    imageSearchLogRepo;
    private final UserRepo              userRepo;
    private final SellerRepo            sellerRepo;
    private final CloudinaryService     cloudinaryService;
    private final RestTemplate          restTemplate;

    @Value("${asi.api.key}")
    private String asiApiKey;

    private static final String ASI_URL = "https://api.asi1.ai/v1/chat/completions";
    private static final String MODEL   = "asi1";

    // ═══════════════════════════════════════════════════════════
    // CORE — CALL ASI:ONE API
    // ═══════════════════════════════════════════════════════════

    private String callAsi(String systemPrompt, String userMessage) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBearerAuth(asiApiKey);

        Map<String, Object> body = new HashMap<>();
        body.put("model", MODEL);
        body.put("messages", List.of(
                Map.of("role", "system", "content", systemPrompt),
                Map.of("role", "user",   "content", userMessage)
        ));

        HttpEntity<Map<String, Object>> entity = new HttpEntity<>(body, headers);

        try {
            ResponseEntity<Map> response = restTemplate.postForEntity(ASI_URL, entity, Map.class);
            List<Map> choices = (List<Map>) response.getBody().get("choices");
            Map message = (Map) choices.get(0).get("message");
            return (String) message.get("content");
        } catch (Exception e) {
            log.error("ASI:One API call failed: {}", e.getMessage());
            throw new RuntimeException("AI service unavailable. Please try again.");
        }
    }

    // ═══════════════════════════════════════════════════════════
    // 1. AI SHOPPING ASSISTANT — General Chat
    // ═══════════════════════════════════════════════════════════

    @Transactional
    public AiChatResponse chat(UUID userId, String userMessage, BigDecimal budget) {
        User user = userRepo.findById(userId)
                .orElseThrow(() -> new RuntimeException("User not found"));

        log.info("AI chat for user [{}]: {}", user.getEmail(), userMessage);

        // Fetch active products as context
        List<Product> products = productRepo.findByProductStatus(
                com.marketPlace.MarketPlace.entity.Enums.ProductStatus.ACTIVE);

        String productContext = buildProductContext(products);

        String systemPrompt = """
                You are an intelligent shopping assistant for a marketplace.
                You help users find products, compare items, make budget decisions,
                and give fashion or lifestyle advice.
                
                Here are the currently available products:
                %s
                
                %s
                
                Rules:
                - Always recommend products from the list above when relevant.
                - If the user has a budget, never recommend products above it.
                - Be friendly, concise, and helpful.
                - Format product recommendations clearly with name, price, and a short reason.
                """.formatted(
                        productContext,
                        budget != null ? "User budget: GHS " + budget : ""
                );

        String aiReply = callAsi(systemPrompt, userMessage);

        // Save session
        saveOrUpdateSession(user, SessionType.SHOPPING_ASSISTANT, budget, userMessage);

        log.info("AI shopping assistant replied for user [{}]", user.getEmail());
        return AiChatResponse.builder()
                .reply(aiReply)
                .sessionType(SessionType.SHOPPING_ASSISTANT.name())
                .timestamp(LocalDateTime.now())
                .build();
    }

    // ═══════════════════════════════════════════════════════════
    // 2. LOCATION-BASED PRODUCT SEARCH
    // ═══════════════════════════════════════════════════════════

    public AiChatResponse searchByLocation(UUID userId, String userLocation, String query) {
        log.info("Location search — user: [{}], location: {}, query: {}", userId, userLocation, query);

        List<Product> locationProducts = productRepo.searchProducts(
                query, null, null, null,
                com.marketPlace.MarketPlace.entity.Enums.ProductStatus.ACTIVE
        ).stream()
                .filter(p -> p.getSeller() != null
                        && p.getSeller().getLocation() != null
                        && p.getSeller().getLocation().toLowerCase()
                               .contains(userLocation.toLowerCase()))
                .collect(Collectors.toList());

        String productContext = buildProductContext(locationProducts);

        String systemPrompt = """
                You are a location-aware shopping assistant.
                The user is located in: %s
                
                These are the available products from sellers near the user:
                %s
                
                Help the user find what they need from nearby sellers.
                Mention the seller's store name and location in your recommendations.
                If no nearby products match, suggest the closest alternatives.
                """.formatted(userLocation, productContext);

        String aiReply = callAsi(systemPrompt, query);

        return AiChatResponse.builder()
                .reply(aiReply)
                .sessionType(SessionType.LOCATION_SEARCH.name())
                .products(locationProducts.stream()
                        .map(this::mapToProductSummary)
                        .collect(Collectors.toList()))
                .timestamp(LocalDateTime.now())
                .build();
    }

    // ═══════════════════════════════════════════════════════════
    // 3. IMAGE-BASED PRODUCT SEARCH
    // ═══════════════════════════════════════════════════════════

    @Transactional
    public AiChatResponse searchByImage(UUID userId, MultipartFile imageFile) throws IOException {
        User user = userRepo.findById(userId)
                .orElseThrow(() -> new RuntimeException("User not found"));

        log.info("Image search initiated by user [{}]", user.getEmail());

        // Upload to Cloudinary to get URL
        Map uploadResult = cloudinaryService.uploadImage(imageFile, "marketPlace/image_searches");
        String imageUrl      = (String) uploadResult.get("secure_url");
        String imagePublicId = (String) uploadResult.get("public_id");

        // Ask AI to describe the image
        String descriptionPrompt = """
                Look at this image URL and describe what product you see in detail.
                Include: product type, color, style, brand if visible, and any notable features.
                Be specific so we can match it to marketplace products.
                Image URL: %s
                """.formatted(imageUrl);

        String aiDescription = callAsi(
                "You are a product recognition AI. Describe products in images precisely.",
                descriptionPrompt
        );

        log.info("AI image description: {}", aiDescription);

        // Search products using AI description as keyword
        List<Product> matched = productRepo.globalSearch(
                extractKeyword(aiDescription)
        );

        // Save image search log
        ImageSearchLog searchLog = ImageSearchLog.builder()
                .user(user)
                .imageUrl(imageUrl)
                .imagePublicId(imagePublicId)
                .aiDescription(aiDescription)
                .matchedProducts(matched)
                .build();
        imageSearchLogRepo.save(searchLog);

        // Ask AI to recommend from matched
        String recommendPrompt = """
                A user uploaded an image. The AI identified it as:
                "%s"
                
                These are the matching products in the marketplace:
                %s
                
                Recommend the best matches and explain why they match the image.
                """.formatted(aiDescription, buildProductContext(matched));

        String finalReply = matched.isEmpty()
                ? "I couldn't find exact matches for your image, but here's what I identified: " + aiDescription
                : callAsi("You are a helpful shopping assistant.", recommendPrompt);

        return AiChatResponse.builder()
                .reply(finalReply)
                .sessionType(SessionType.IMAGE_SEARCH.name())
                .products(matched.stream().map(this::mapToProductSummary).collect(Collectors.toList()))
                .timestamp(LocalDateTime.now())
                .build();
    }

    // ═══════════════════════════════════════════════════════════
    // 4. FASHION & BUDGET ADVISOR
    // ═══════════════════════════════════════════════════════════

    public AiChatResponse fashionAndBudgetAdvice(UUID userId,
                                                  String query,
                                                  BigDecimal budget,
                                                  String occasion) {
        log.info("Fashion/budget advice for user [{}] — budget: {}, occasion: {}", userId, budget, occasion);

        List<Product> products = productRepo.findByProductStatus(
                com.marketPlace.MarketPlace.entity.Enums.ProductStatus.ACTIVE);

        String productContext = buildProductContext(products);

        String systemPrompt = """
                You are a personal fashion and budget advisor for a marketplace.
                
                User's occasion: %s
                User's budget: GHS %s
                
                Available products:
                %s
                
                Give personalized fashion advice:
                - Suggest outfit combinations from the products.
                - Stay strictly within the user's budget.
                - Explain why each item works for the occasion.
                - Calculate the total cost of suggested items.
                - If budget is tight, suggest the best value combinations.
                """.formatted(
                        occasion != null ? occasion : "general",
                        budget != null ? budget : "not specified",
                        productContext
                );

        String aiReply = callAsi(systemPrompt, query);
        saveOrUpdateSession(userRepo.findById(userId).orElseThrow(), SessionType.FASHION_ADVISOR, budget, query);

        return AiChatResponse.builder()
                .reply(aiReply)
                .sessionType(SessionType.FASHION_ADVISOR.name())
                .timestamp(LocalDateTime.now())
                .build();
    }

    // ═══════════════════════════════════════════════════════════
    // 5. SELLER — AI LISTING GENERATOR
    // ═══════════════════════════════════════════════════════════

    public AiChatResponse generateProductListing(UUID sellerId,
                                                   String productName,
                                                   String basicDetails) {
        log.info("Generating AI listing for seller [{}] — product: {}", sellerId, productName);

        String systemPrompt = """
                You are a professional product listing writer for an e-commerce marketplace.
                Generate a compelling product listing that will attract buyers.
                
                Return ONLY a JSON object in this exact format:
                {
                  "title": "optimized product title",
                  "description": "detailed, compelling product description (2-3 paragraphs)",
                  "keyFeatures": ["feature1", "feature2", "feature3"],
                  "tags": ["tag1", "tag2", "tag3", "tag4", "tag5"],
                  "suggestedPrice": "price range suggestion",
                  "targetAudience": "who this product is for"
                }
                """;

        String aiReply = callAsi(systemPrompt,
                "Product: " + productName + ". Details: " + basicDetails);

        return AiChatResponse.builder()
                .reply(aiReply)
                .sessionType(SessionType.LISTING_GENERATOR.name())
                .timestamp(LocalDateTime.now())
                .build();
    }

    // ═══════════════════════════════════════════════════════════
    // 6. SELLER — PRICE SUGGESTION AI
    // ═══════════════════════════════════════════════════════════

    public AiChatResponse suggestPrice(UUID sellerId,
                                        String productName,
                                        String productDetails,
                                        String condition) {
        log.info("Price suggestion for seller [{}] — product: {}", sellerId, productName);

        // Get competitor prices from existing products
        List<Product> similar = productRepo.findByNameContainingIgnoreCase(productName);
        String competitorPrices = similar.stream()
                .map(p -> p.getName() + " → GHS " + p.getPrice())
                .collect(Collectors.joining("\n"));

        String systemPrompt = """
                You are a pricing intelligence AI for a marketplace in Ghana.
                
                Analyze competitor prices and suggest the optimal selling price.
                
                Competitor products and prices:
                %s
                
                Return a JSON object:
                {
                  "suggestedPrice": 0.00,
                  "priceRange": {"min": 0.00, "max": 0.00},
                  "expectedDemand": "High/Medium/Low",
                  "reasoning": "explanation of pricing strategy",
                  "discountSuggestion": "optional discount strategy"
                }
                """.formatted(competitorPrices.isEmpty() ? "No competitor data available" : competitorPrices);

        String aiReply = callAsi(systemPrompt,
                "Product: " + productName
                        + ". Details: " + productDetails
                        + ". Condition: " + (condition != null ? condition : "New"));

        return AiChatResponse.builder()
                .reply(aiReply)
                .sessionType(SessionType.PRICE_ADVISOR.name())
                .timestamp(LocalDateTime.now())
                .build();
    }

    // ═══════════════════════════════════════════════════════════
    // 7. SELLER — SMART INVENTORY ASSISTANT
    // ═══════════════════════════════════════════════════════════

    public AiChatResponse analyzeInventory(UUID sellerId) {
        Seller seller = sellerRepo.findById(sellerId)
                .orElseThrow(() -> new RuntimeException("Seller not found"));

        log.info("Inventory analysis for seller [{}]", seller.getStoreName());

        List<Product> products = productRepo.findBySellerId(sellerId);

        String inventoryContext = products.stream()
                .map(p -> "- %s | Stock: %d | Price: GHS %s | Views: %d | Status: %s"
                        .formatted(p.getName(), p.getStock(), p.getPrice(),
                                   p.getViewsCount(), p.getProductStatus()))
                .collect(Collectors.joining("\n"));

        // Get trending products for context
        List<TrendingProducts> trending = trendingProductsRepo
                .findByExpiresAtAfterOrderByTrendingScoreDesc(LocalDateTime.now());
        String trendingContext = trending.stream()
                .map(t -> t.getProduct().getName() + " (score: " + t.getTrendingScore() + ")")
                .collect(Collectors.joining(", "));

        String systemPrompt = """
                You are an intelligent inventory management assistant for a marketplace seller.
                
                Analyze the seller's inventory and provide actionable insights.
                
                Current Trending Products on Platform:
                %s
                
                Provide analysis in this JSON format:
                {
                  "lowStockAlerts": ["product names with stock < 5"],
                  "outOfStock": ["product names with stock = 0"],
                  "topPerformers": ["products with highest views"],
                  "restockSuggestions": ["specific restock recommendations"],
                  "trendingOpportunities": ["trending categories seller should stock"],
                  "overallHealthScore": "Good/Fair/Poor",
                  "summary": "brief inventory health summary"
                }
                """.formatted(trendingContext.isEmpty() ? "No trending data available" : trendingContext);

        String aiReply = callAsi(systemPrompt,
                "Here is my current inventory:\n" + inventoryContext);

        return AiChatResponse.builder()
                .reply(aiReply)
                .sessionType(SessionType.INVENTORY_ASSISTANT.name())
                .timestamp(LocalDateTime.now())
                .build();
    }

    // ═══════════════════════════════════════════════════════════
    // 8. SELLER — VISIBILITY IMPROVEMENT
    // ═══════════════════════════════════════════════════════════

    public AiChatResponse improveProductVisibility(UUID sellerId, UUID productId) {
        Product product = productRepo.findById(productId)
                .orElseThrow(() -> new RuntimeException("Product not found"));

        log.info("Visibility improvement for product [{}] by seller [{}]", product.getName(), sellerId);

        List<TrendingProducts> trending = trendingProductsRepo
                .findByExpiresAtAfterOrderByTrendingScoreDesc(LocalDateTime.now());
        String trendingKeywords = trending.stream()
                .map(TrendingProducts::getKeyword)
                .filter(Objects::nonNull)
                .collect(Collectors.joining(", "));

        String systemPrompt = """
                You are a marketplace SEO and visibility expert.
                
                Help the seller improve their product's visibility and sales.
                
                Current Trending Keywords: %s
                
                Return JSON:
                {
                  "improvedTitle": "SEO-optimized title",
                  "improvedDescription": "compelling updated description",
                  "recommendedKeywords": ["keyword1", "keyword2"],
                  "pricingAdvice": "pricing recommendation",
                  "promotionTips": ["tip1", "tip2", "tip3"],
                  "trendAlignment": "how to align with current trends"
                }
                """.formatted(trendingKeywords.isEmpty() ? "No trending data" : trendingKeywords);

        String aiReply = callAsi(systemPrompt,
                "Product: %s | Price: GHS %s | Views: %d | Description: %s"
                        .formatted(product.getName(), product.getPrice(),
                                   product.getViewsCount(), product.getProductDescription()));

        return AiChatResponse.builder()
                .reply(aiReply)
                .sessionType(SessionType.VISIBILITY_ADVISOR.name())
                .timestamp(LocalDateTime.now())
                .build();
    }

    // ═══════════════════════════════════════════════════════════
    // 9. TRENDING PRODUCTS ANALYZER
    // ═══════════════════════════════════════════════════════════

    public AiChatResponse analyzeTrends(UUID userId) {
        log.info("Trend analysis requested by user [{}]", userId);

        List<TrendingProducts> trending = trendingProductsRepo
                .findByExpiresAtAfterOrderByTrendingScoreDesc(LocalDateTime.now());

        List<Product> topViewed = productRepo.findTop10ByProductStatusOrderByViewsCountDesc(
                com.marketPlace.MarketPlace.entity.Enums.ProductStatus.ACTIVE);

        String trendingContext = trending.stream()
                .map(t -> "- %s | Score: %d | Keyword: %s"
                        .formatted(t.getProduct().getName(),
                                   t.getTrendingScore(), t.getKeyword()))
                .collect(Collectors.joining("\n"));

        String topViewedContext = topViewed.stream()
                .map(p -> "- %s | Views: %d | Price: GHS %s"
                        .formatted(p.getName(), p.getViewsCount(), p.getPrice()))
                .collect(Collectors.joining("\n"));

        String systemPrompt = """
                You are a marketplace trend analyst.
                
                Analyze the current trending products and provide insights for buyers and sellers.
                
                Top Viewed Products:
                %s
                
                Give:
                1. What categories are trending
                2. Best deals right now
                3. Predictions for upcoming trends
                4. Buying advice based on trends
                """.formatted(topViewedContext);

        String aiReply = callAsi(systemPrompt,
                "What are the current trends?\n\nTrending data:\n" + trendingContext);

        return AiChatResponse.builder()
                .reply(aiReply)
                .sessionType(SessionType.TREND_ANALYZER.name())
                .products(topViewed.stream().map(this::mapToProductSummary).collect(Collectors.toList()))
                .timestamp(LocalDateTime.now())
                .build();
    }

    // ═══════════════════════════════════════════════════════════
    // 10. PRODUCT COMPARISON
    // ═══════════════════════════════════════════════════════════

    public AiChatResponse compareProducts(UUID userId, List<UUID> productIds, String userQuery) {
        log.info("Product comparison for user [{}] — {} products", userId, productIds.size());

        List<Product> products = productIds.stream()
                .map(id -> productRepo.findById(id)
                        .orElseThrow(() -> new RuntimeException("Product not found: " + id)))
                .collect(Collectors.toList());

        String productContext = products.stream()
                .map(p -> """
                        Product: %s
                        Price: GHS %s
                        Brand: %s
                        Description: %s
                        Stock: %d
                        Discounted: %s %s
                        ---
                        """.formatted(
                                p.getName(), p.getPrice(), p.getBrand(),
                                p.getProductDescription(), p.getStock(),
                                p.isDiscounted() ? "Yes → GHS " + p.getDiscountPrice() : "No", ""
                        ))
                .collect(Collectors.joining("\n"));

        String systemPrompt = """
                You are a product comparison expert.
                Compare these products objectively and help the user make the best decision.
                
                Consider: price, value for money, features, brand reputation.
                Give a clear winner recommendation with reasoning.
                """;

        String aiReply = callAsi(systemPrompt,
                "Compare these products:\n" + productContext
                        + "\nUser question: " + userQuery);

        return AiChatResponse.builder()
                .reply(aiReply)
                .sessionType(SessionType.SHOPPING_ASSISTANT.name())
                .products(products.stream().map(this::mapToProductSummary).collect(Collectors.toList()))
                .timestamp(LocalDateTime.now())
                .build();
    }

    // ═══════════════════════════════════════════════════════════
    // PRIVATE HELPERS
    // ═══════════════════════════════════════════════════════════

    private String buildProductContext(List<Product> products) {
        if (products.isEmpty()) return "No products available.";
        return products.stream()
                .limit(30) // avoid token overflow
                .map(p -> "- %s | GHS %s%s | Brand: %s | Stock: %d | Seller: %s (%s)"
                        .formatted(
                                p.getName(),
                                p.isDiscounted() ? p.getDiscountPrice() : p.getPrice(),
                                p.isDiscounted() ? " (was GHS " + p.getPrice() + ")" : "",
                                p.getBrand(),
                                p.getStock(),
                                p.getSeller() != null ? p.getSeller().getStoreName() : "N/A",
                                p.getSeller() != null ? p.getSeller().getLocation() : "N/A"
                        ))
                .collect(Collectors.joining("\n"));
    }

    private ProductSummaryResponse mapToProductSummary(Product p) {
        String primaryImage = p.getImages().stream()
                .filter(img -> img.getDisplayOrder() == 0)
                .findFirst()
                .map(ProductImage::getImageUrl)
                .orElse(null);

        return ProductSummaryResponse.builder()
                .id(p.getId())
                .name(p.getName())
                .price(p.getPrice())
                .isDiscounted(p.isDiscounted())
                .discountPrice(p.getDiscountPrice())
                .brand(p.getBrand())
                .stock(p.getStock())
                .viewsCount(p.getViewsCount())
                .primaryImageUrl(primaryImage)
                .build();
    }

    private void saveOrUpdateSession(User user, SessionType type,
                                      BigDecimal budget, String lastMessage) {
        AiSession session = AiSession.builder()
                .user(user)
                .sessionType(type)
                .budget(budget)
                .createdAt(LocalDateTime.now())
                .lastActive(LocalDateTime.now())
                .metadata(Map.of("lastMessage", lastMessage))
                .build();
        aiSessionRepo.save(session);
    }

    private String extractKeyword(String aiDescription) {
        // Take first 5 meaningful words as search keyword
        String[] words = aiDescription.split("\\s+");
        return Arrays.stream(words)
                .filter(w -> w.length() > 3)
                .limit(3)
                .collect(Collectors.joining(" "));
    }
}