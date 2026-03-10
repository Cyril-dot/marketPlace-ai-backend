package com.marketPlace.MarketPlace.Service;

import com.marketPlace.MarketPlace.dtos.*;
import com.marketPlace.MarketPlace.entity.*;
import com.marketPlace.MarketPlace.entity.Enums.ProductStatus;
import com.marketPlace.MarketPlace.entity.Repo.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class SellerProductService {

    private final ProductRepo           productRepo;
    private final ProductImageRepo      productImageRepo;
    private final SellerRepo            sellerRepo;
    private final ProductCategoryRepo   categoryRepo;
    private final CategoryIconRepo      categoryIconRepo;
    private final CloudinaryService     cloudinaryService;

    // ═══════════════════════════════════════════════════════════
    //  CATEGORY MANAGEMENT
    // ═══════════════════════════════════════════════════════════

    // ── CREATE CATEGORY ──────────────────────────────────────
    @Transactional
    public CategoryResponse createCategory(CreateCategoryRequest request,
                                           MultipartFile iconFile,
                                           UUID sellerId) throws IOException {
        Seller seller = findSellerById(sellerId);

        log.info("Seller [{}] creating category: {}", seller.getStoreName(), request.getName());

        String slug = (request.getSlug() != null && !request.getSlug().isBlank())
                ? request.getSlug().toLowerCase()
                : request.getName().toLowerCase().replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");

        if (categoryRepo.existsByNameIgnoreCase(request.getName())) {
            log.warn("Category already exists: {}", request.getName());
            throw new RuntimeException("Category '" + request.getName() + "' already exists");
        }
        if (categoryRepo.existsBySlug(slug)) {
            log.warn("Category slug already exists: {}", slug);
            throw new RuntimeException("Slug '" + slug + "' is already taken");
        }

        CategoryIcon icon = null;
        if (iconFile != null && !iconFile.isEmpty()) {
            Map uploadResult = cloudinaryService.uploadImage(iconFile, "marketPlace/category_icons");
            icon = categoryIconRepo.save(CategoryIcon.builder()
                    .imageUrl((String) uploadResult.get("secure_url"))
                    .imagePublicId((String) uploadResult.get("public_id"))
                    .build());
            log.info("Category icon uploaded for: {}", request.getName());
        }

        ProductCategory category = ProductCategory.builder()
                .name(request.getName())
                .slug(slug)
                .icon(icon)
                .seller(seller)
                .build();

        ProductCategory saved = categoryRepo.save(category);
        log.info("Category created: [{}] by seller [{}]", saved.getName(), seller.getStoreName());
        return mapToCategoryResponse(saved);
    }

    // ── UPDATE CATEGORY ──────────────────────────────────────
    @Transactional
    public CategoryResponse updateCategory(UUID categoryId,
                                           CreateCategoryRequest request,
                                           MultipartFile iconFile,
                                           UUID sellerId) throws IOException {
        ProductCategory category = findCategoryById(categoryId);
        validateSellerOwnsCategory(category, sellerId);

        log.info("Updating category [{}] for seller [{}]", category.getName(), sellerId);

        String slug = (request.getSlug() != null && !request.getSlug().isBlank())
                ? request.getSlug().toLowerCase()
                : request.getName().toLowerCase().replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");

        category.setName(request.getName());
        category.setSlug(slug);

        if (iconFile != null && !iconFile.isEmpty()) {
            if (category.getIcon() != null) {
                cloudinaryService.deleteImage(category.getIcon().getImagePublicId());
                categoryIconRepo.delete(category.getIcon());
                log.info("Old category icon deleted for: {}", category.getName());
            }
            Map uploadResult = cloudinaryService.uploadImage(iconFile, "marketPlace/category_icons");
            CategoryIcon newIcon = categoryIconRepo.save(CategoryIcon.builder()
                    .imageUrl((String) uploadResult.get("secure_url"))
                    .imagePublicId((String) uploadResult.get("public_id"))
                    .build());
            category.setIcon(newIcon);
        }

        ProductCategory updated = categoryRepo.save(category);
        log.info("Category updated: [{}]", updated.getName());
        return mapToCategoryResponse(updated);
    }

    // ── DELETE CATEGORY ──────────────────────────────────────
    @Transactional
    public String deleteCategory(UUID categoryId, UUID sellerId) throws IOException {
        ProductCategory category = findCategoryById(categoryId);
        validateSellerOwnsCategory(category, sellerId);

        log.info("Deleting category [{}] for seller [{}]", category.getName(), sellerId);

        if (category.getIcon() != null) {
            cloudinaryService.deleteImage(category.getIcon().getImagePublicId());
        }

        categoryRepo.delete(category);
        log.info("Category deleted: [{}]", category.getName());
        return "Category '" + category.getName() + "' deleted successfully";
    }

    // ── GET SELLER CATEGORIES ────────────────────────────────
    public List<CategoryResponse> getSellerCategories(UUID sellerId) {
        log.info("Fetching categories for seller [{}]", sellerId);
        return categoryRepo.findBySellerId(sellerId)
                .stream()
                .map(this::mapToCategoryResponse)
                .collect(Collectors.toList());
    }

    // ═══════════════════════════════════════════════════════════
    //  PRODUCT MANAGEMENT
    // ═══════════════════════════════════════════════════════════

    // ── ADD PRODUCT ──────────────────────────────────────────
    @Transactional
    public CreateProductResponse addProduct(CreateProductRequest request,
                                            List<MultipartFile> images,
                                            UUID sellerId) throws IOException {
        Seller seller = findSellerById(sellerId);
        ProductCategory category = findCategoryById(request.getCategoryId());
        validateSellerOwnsCategory(category, sellerId);

        log.info("Seller [{}] adding product: {}", seller.getStoreName(), request.getName());

        BigDecimal discountPrice = request.isDiscounted() ? request.getDiscountPrice() : null;

        if (request.isDiscounted() && (request.getDiscountPrice() == null
                || request.getDiscountPrice().compareTo(request.getPrice()) >= 0)) {
            throw new RuntimeException("Discount price must be less than the original price");
        }

        Product product = Product.builder()
                .name(request.getName())
                .productDescription(request.getProductDescription())
                .price(request.getPrice())
                .brand(request.getBrand())
                .stock(request.getStock())
                .isDiscounted(request.isDiscounted())
                .discountPrice(discountPrice)
                .productStatus(ProductStatus.ACTIVE)
                .viewsCount(0)
                .seller(seller)
                .build();

        Product saved = productRepo.save(product);

        category.setProduct(saved);
        categoryRepo.save(category);

        if (images != null && !images.isEmpty()) {
            List<ProductImage> productImages = uploadImages(images, saved, 0);
            productImageRepo.saveAll(productImages);
            saved.setImages(productImages);
        }

        log.info("Product added: [{}] under category [{}] with {} image(s)",
                saved.getName(), category.getName(), saved.getImages().size());

        return mapToCreateProductResponse(saved, category);
    }

    // ── UPDATE PRODUCT ───────────────────────────────────────
    @Transactional
    public CreateProductResponse updateProduct(UUID productId,
                                               UpdateProductRequest request,
                                               List<MultipartFile> newImages,
                                               UUID sellerId) throws IOException {
        Product product = findProductById(productId);
        validateSellerOwnsProduct(product, sellerId);

        log.info("Seller [{}] updating product [{}]", sellerId, product.getName());

        if (request.getName() != null)               product.setName(request.getName());
        if (request.getProductDescription() != null) product.setProductDescription(request.getProductDescription());
        if (request.getPrice() != null)              product.setPrice(request.getPrice());
        if (request.getBrand() != null)              product.setBrand(request.getBrand());
        if (request.getStock() != null)              product.setStock(request.getStock());
        if (request.getIsDiscounted() != null)       product.setDiscounted(request.getIsDiscounted());
        if (request.getDiscountPrice() != null)      product.setDiscountPrice(request.getDiscountPrice());

        ProductCategory category = categoryRepo.findByProductId(productId).orElse(null);
        if (request.getCategoryId() != null) {
            category = findCategoryById(request.getCategoryId());
            validateSellerOwnsCategory(category, sellerId);
            category.setProduct(product);
            categoryRepo.save(category);
            log.info("Product category updated to [{}]", category.getName());
        }

        if (request.getImageIdsToDelete() != null && !request.getImageIdsToDelete().isEmpty()) {
            for (Long imageId : request.getImageIdsToDelete()) {
                productImageRepo.findById(imageId).ifPresent(img -> {
                    try {
                        cloudinaryService.deleteImage(img.getImagePublicId());
                        productImageRepo.delete(img);
                        log.info("Deleted image [{}] from product [{}]", imageId, productId);
                    } catch (IOException e) {
                        throw new RuntimeException("Failed to delete image: " + imageId, e);
                    }
                });
            }
            product.getImages().removeIf(img -> request.getImageIdsToDelete().contains(img.getId()));
        }

        if (newImages != null && !newImages.isEmpty()) {
            int maxOrder = product.getImages().stream()
                    .mapToInt(ProductImage::getDisplayOrder)
                    .max().orElse(-1);
            List<ProductImage> added = uploadImages(newImages, product, maxOrder + 1);
            productImageRepo.saveAll(added);
            product.getImages().addAll(added);
            log.info("Added {} new image(s) to product [{}]", added.size(), product.getName());
        }

        product.setUpdatedAt(java.time.LocalDateTime.now());
        Product updated = productRepo.save(product);
        log.info("Product updated: [{}]", updated.getName());
        return mapToCreateProductResponse(updated, category);
    }

    // ── REPLACE ALL IMAGES ───────────────────────────────────
    @Transactional
    public CreateProductResponse replaceAllImages(UUID productId,
                                                  List<MultipartFile> newImages,
                                                  UUID sellerId) throws IOException {
        Product product = findProductById(productId);
        validateSellerOwnsProduct(product, sellerId);

        log.info("Replacing all images for product [{}]", product.getName());

        for (ProductImage img : product.getImages()) {
            cloudinaryService.deleteImage(img.getImagePublicId());
        }
        productImageRepo.deleteByProductId(productId);
        product.getImages().clear();

        if (newImages != null && !newImages.isEmpty()) {
            List<ProductImage> uploaded = uploadImages(newImages, product, 0);
            productImageRepo.saveAll(uploaded);
            product.setImages(uploaded);
            log.info("Uploaded {} new image(s) for product [{}]", uploaded.size(), product.getName());
        }

        ProductCategory category = categoryRepo.findByProductId(productId).orElse(null);
        return mapToCreateProductResponse(productRepo.save(product), category);
    }

    // ── UPDATE STOCK ─────────────────────────────────────────
    @Transactional
    public CreateProductResponse updateStock(UUID productId, int newStock, UUID sellerId) {
        Product product = findProductById(productId);
        validateSellerOwnsProduct(product, sellerId);

        log.info("Updating stock for product [{}] to {}", product.getName(), newStock);
        product.setStock(newStock);
        productRepo.save(product);

        ProductCategory category = categoryRepo.findByProductId(productId).orElse(null);
        return mapToCreateProductResponse(product, category);
    }

    // ── UPDATE PRODUCT STATUS ────────────────────────────────
    @Transactional
    public CreateProductResponse updateProductStatus(UUID productId,
                                                     ProductStatus status,
                                                     UUID sellerId) {
        Product product = findProductById(productId);
        validateSellerOwnsProduct(product, sellerId);

        log.info("Updating status for product [{}] to {}", product.getName(), status);
        product.setProductStatus(status);
        product.setUpdatedAt(java.time.LocalDateTime.now());
        productRepo.save(product);

        ProductCategory category = categoryRepo.findByProductId(productId).orElse(null);
        return mapToCreateProductResponse(product, category);
    }

    // ── DELETE PRODUCT ───────────────────────────────────────
    @Transactional
    public String deleteProduct(UUID productId, UUID sellerId) throws IOException {
        Product product = findProductById(productId);
        validateSellerOwnsProduct(product, sellerId);

        log.info("Deleting product [{}] for seller [{}]", product.getName(), sellerId);

        // ── Step 1: Delete all Cloudinary images ──────────────
        for (ProductImage img : product.getImages()) {
            try {
                cloudinaryService.deleteImage(img.getImagePublicId());
            } catch (Exception e) {
                // Log but don't block deletion if Cloudinary fails
                log.warn("Failed to delete Cloudinary image [{}]: {}", img.getImagePublicId(), e.getMessage());
            }
        }

        // ── Step 2: Delete product_images rows ────────────────
        productImageRepo.deleteByProductId(productId);
        product.getImages().clear();

        // ── Step 3: Unlink product from product_category ──────
        // This nullifies the FK in product_category before we delete the product row,
        // which prevents the "fk2k3smhbruedlcrvu6clued06x" constraint violation.
        categoryRepo.findByProductId(productId).ifPresent(cat -> {
            cat.setProduct(null);
            categoryRepo.save(cat);
            log.info("Unlinked product [{}] from category [{}]", product.getName(), cat.getName());
        });

        // ── Step 4: Now safe to delete the product ────────────
        productRepo.delete(product);
        log.info("Product deleted: [{}]", product.getName());
        return "Product '" + product.getName() + "' deleted successfully";
    }

    // ═══════════════════════════════════════════════════════════
    //  READ / VIEW OPERATIONS
    // ═══════════════════════════════════════════════════════════

    // ── VIEW ALL SELLER PRODUCTS ─────────────────────────────
    public List<ProductSummaryResponse> getMyProducts(UUID sellerId) {
        log.info("Fetching all products for seller [{}]", sellerId);
        return productRepo.findBySellerId(sellerId)
                .stream()
                .map(p -> {
                    ProductCategory cat = categoryRepo.findByProductId(p.getId()).orElse(null);
                    return mapToSummaryResponse(p, cat);
                })
                .collect(Collectors.toList());
    }

    // ── VIEW PRODUCTS BY STATUS ──────────────────────────────
    public List<ProductSummaryResponse> getMyProductsByStatus(UUID sellerId, ProductStatus status) {
        log.info("Fetching [{}] products for seller [{}]", status, sellerId);
        return productRepo.findBySellerIdAndProductStatus(sellerId, status)
                .stream()
                .map(p -> {
                    ProductCategory cat = categoryRepo.findByProductId(p.getId()).orElse(null);
                    return mapToSummaryResponse(p, cat);
                })
                .collect(Collectors.toList());
    }

    // ── VIEW PRODUCT DETAILS ─────────────────────────────────
    @Transactional
    public ProductDetailsResponse getProductDetails(UUID productId) {
        Product product = findProductById(productId);

        productRepo.incrementViewCount(productId);
        product.setViewsCount(product.getViewsCount() + 1);
        productRepo.save(product);

        log.info("Fetching details for product [{}]", product.getName());
        ProductCategory category = categoryRepo.findByProductId(productId).orElse(null);
        return mapToDetailsResponse(product, category);
    }

    // ── VIEW PRODUCTS BY CATEGORY ────────────────────────────
    public List<ProductSummaryResponse> getProductsByCategory(String slug) {
        log.info("Fetching products by category slug: {}", slug);
        ProductCategory category = categoryRepo.findBySlug(slug)
                .orElseThrow(() -> new RuntimeException("Category not found: " + slug));

        return productRepo.findBySellerId(category.getSeller().getId())
                .stream()
                .filter(p -> {
                    ProductCategory cat = categoryRepo.findByProductId(p.getId()).orElse(null);
                    return cat != null && cat.getSlug().equals(slug);
                })
                .map(p -> mapToSummaryResponse(p, category))
                .collect(Collectors.toList());
    }

    // ── SEARCH PRODUCTS ──────────────────────────────────────
    public List<ProductSummaryResponse> searchProducts(String keyword,
                                                       String brand,
                                                       java.math.BigDecimal minPrice,
                                                       java.math.BigDecimal maxPrice) {
        log.info("Searching products — keyword: {}, brand: {}", keyword, brand);
        return productRepo.searchProducts(keyword, brand, minPrice, maxPrice, ProductStatus.ACTIVE)
                .stream()
                .map(p -> {
                    ProductCategory cat = categoryRepo.findByProductId(p.getId()).orElse(null);
                    return mapToSummaryResponse(p, cat);
                })
                .collect(Collectors.toList());
    }

    // ── GLOBAL SEARCH ────────────────────────────────────────
    public List<ProductSummaryResponse> globalSearch(String keyword) {
        if (keyword == null || keyword.isBlank()) {
            log.warn("Global search called with empty keyword");
            throw new RuntimeException("Search keyword cannot be empty");
        }

        log.info("Global search initiated for keyword: '{}'", keyword.trim());
        List<Product> results = productRepo.globalSearch(keyword.trim());

        if (results.isEmpty()) {
            log.info("No products found for keyword: '{}'", keyword.trim());
            return new ArrayList<>();
        }

        log.info("Found {} product(s) for keyword: '{}'", results.size(), keyword.trim());

        return results.stream()
                .map(p -> {
                    ProductCategory cat = categoryRepo.findByProductId(p.getId()).orElse(null);
                    return mapToSummaryResponse(p, cat);
                })
                .collect(Collectors.toList());
    }

    // ── TOP TRENDING PRODUCTS ────────────────────────────────
    public List<ProductSummaryResponse> getTopTrendingProducts() {
        log.info("Fetching top trending products");
        return productRepo.findTop10ByProductStatusOrderByViewsCountDesc(ProductStatus.ACTIVE)
                .stream()
                .map(p -> {
                    ProductCategory cat = categoryRepo.findByProductId(p.getId()).orElse(null);
                    return mapToSummaryResponse(p, cat);
                })
                .collect(Collectors.toList());
    }

    // ── DISCOUNTED PRODUCTS ──────────────────────────────────
    public List<ProductSummaryResponse> getDiscountedProducts() {
        log.info("Fetching discounted products");
        return productRepo.findByIsDiscountedTrueAndProductStatus(ProductStatus.ACTIVE)
                .stream()
                .map(p -> {
                    ProductCategory cat = categoryRepo.findByProductId(p.getId()).orElse(null);
                    return mapToSummaryResponse(p, cat);
                })
                .collect(Collectors.toList());
    }

    // ── LOW STOCK ALERT ──────────────────────────────────────
    public List<ProductSummaryResponse> getLowStockProducts(UUID sellerId, int threshold) {
        log.warn("Fetching low stock products for seller [{}] with threshold {}", sellerId, threshold);
        return productRepo.findByStockLessThanEqual(threshold)
                .stream()
                .filter(p -> p.getSeller().getId().equals(sellerId))
                .map(p -> {
                    ProductCategory cat = categoryRepo.findByProductId(p.getId()).orElse(null);
                    return mapToSummaryResponse(p, cat);
                })
                .collect(Collectors.toList());
    }

    // ═══════════════════════════════════════════════════════════
    //  PRIVATE HELPERS
    // ═══════════════════════════════════════════════════════════

    private List<ProductImage> uploadImages(List<MultipartFile> files,
                                            Product product,
                                            int startOrder) throws IOException {
        List<ProductImage> result = new ArrayList<>();
        int order = startOrder;

        for (MultipartFile file : files) {
            if (file == null || file.isEmpty()) continue;

            Map uploadResult = cloudinaryService.uploadImage(file, "marketPlace/products");

            result.add(ProductImage.builder()
                    .imageUrl((String) uploadResult.get("secure_url"))
                    .imagePublicId((String) uploadResult.get("public_id"))
                    .displayOrder(order++)
                    .product(product)
                    .build());
        }
        return result;
    }

    private Seller findSellerById(UUID sellerId) {
        return sellerRepo.findById(sellerId)
                .orElseThrow(() -> {
                    log.error("Seller not found: {}", sellerId);
                    return new RuntimeException("Seller not found: " + sellerId);
                });
    }

    private Product findProductById(UUID productId) {
        return productRepo.findById(productId)
                .orElseThrow(() -> {
                    log.error("Product not found: {}", productId);
                    return new RuntimeException("Product not found: " + productId);
                });
    }

    private ProductCategory findCategoryById(UUID categoryId) {
        return categoryRepo.findById(categoryId)
                .orElseThrow(() -> {
                    log.error("Category not found: {}", categoryId);
                    return new RuntimeException("Category not found: " + categoryId);
                });
    }

    private void validateSellerOwnsProduct(Product product, UUID sellerId) {
        if (!product.getSeller().getId().equals(sellerId)) {
            log.error("Seller [{}] does not own product [{}]", sellerId, product.getId());
            throw new RuntimeException("You do not have permission to modify this product");
        }
    }

    private void validateSellerOwnsCategory(ProductCategory category, UUID sellerId) {
        if (!category.getSeller().getId().equals(sellerId)) {
            log.error("Seller [{}] does not own category [{}]", sellerId, category.getId());
            throw new RuntimeException("You do not have permission to modify this category");
        }
    }

    // ─── Mappers ─────────────────────────────────────────────

    private ProductImageResponse mapImage(ProductImage img) {
        return ProductImageResponse.builder()
                .id(img.getId())
                .imageUrl(img.getImageUrl())
                .imagePublicId(img.getImagePublicId())
                .displayOrder(img.getDisplayOrder())
                .build();
    }

    private CategoryResponse mapToCategoryResponse(ProductCategory cat) {
        return CategoryResponse.builder()
                .id(cat.getId())
                .name(cat.getName())
                .slug(cat.getSlug())
                .icon(cat.getIcon() != null ? CategoryIconResponse.builder()
                        .id(cat.getIcon().getId())
                        .imageUrl(cat.getIcon().getImageUrl())
                        .imagePublicId(cat.getIcon().getImagePublicId())
                        .build() : null)
                .build();
    }

    private SellerSummaryResponse mapSeller(Seller seller) {
        return SellerSummaryResponse.builder()
                .id(seller.getId())
                .fullName(seller.getFullName())
                .storeName(seller.getStoreName())
                .location(seller.getLocation())
                .profilePic(seller.getProfilePic() != null ? ProfilePicResponse.builder()
                        .id(seller.getProfilePic().getId())
                        .imageUrl(seller.getProfilePic().getImageUrl())
                        .imagePublicId(seller.getProfilePic().getImagePublicId())
                        .build() : null)
                .build();
    }

    private CreateProductResponse mapToCreateProductResponse(Product p, ProductCategory category) {
        return CreateProductResponse.builder()
                .id(p.getId())
                .name(p.getName())
                .price(p.getPrice())
                .brand(p.getBrand())
                .stock(p.getStock())
                .productStatus(p.getProductStatus().name())
                .category(category != null ? mapToCategoryResponse(category) : null)
                .images(p.getImages().stream().map(this::mapImage).collect(Collectors.toList()))
                .createdAt(p.getCreatedAt())
                .build();
    }

    private ProductSummaryResponse mapToSummaryResponse(Product p, ProductCategory category) {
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
                .productStatus(p.getProductStatus().name())
                .stock(p.getStock())
                .viewsCount(p.getViewsCount())
                .primaryImageUrl(primaryImage)
                .categoryName(category != null ? category.getName() : null)
                .categorySlug(category != null ? category.getSlug() : null)
                .build();
    }

    private ProductDetailsResponse mapToDetailsResponse(Product p, ProductCategory category) {
        return ProductDetailsResponse.builder()
                .id(p.getId())
                .name(p.getName())
                .price(p.getPrice())
                .productDescription(p.getProductDescription())
                .isDiscounted(p.isDiscounted())
                .discountPrice(p.getDiscountPrice())
                .stock(p.getStock())
                .brand(p.getBrand())
                .productStatus(p.getProductStatus().name())
                .viewsCount(p.getViewsCount())
                .images(p.getImages().stream().map(this::mapImage).collect(Collectors.toList()))
                .category(category != null ? mapToCategoryResponse(category) : null)
                .seller(p.getSeller() != null ? mapSeller(p.getSeller()) : null)
                .createdAt(p.getCreatedAt())
                .updatedAt(p.getUpdatedAt())
                .build();
    }
}