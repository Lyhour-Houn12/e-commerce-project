package com.ecommerce.project.service.impl;

import com.ecommerce.project.entity.Cart;
import com.ecommerce.project.entity.Category;
import com.ecommerce.project.entity.Product;
import com.ecommerce.project.exception.APIException;
import com.ecommerce.project.exception.ResourceNotFoundException;
import com.ecommerce.project.payload.ProductDTO;
import com.ecommerce.project.payload.ProductResponse;
import com.ecommerce.project.repository.CartRepository;
import com.ecommerce.project.repository.CategoryRepository;
import com.ecommerce.project.repository.ProductRepository;
import com.ecommerce.project.service.AuditService;
import com.ecommerce.project.service.CartService;
import com.ecommerce.project.service.FileService;
import com.ecommerce.project.service.PricingService;
import com.ecommerce.project.service.ProductService;
import com.ecommerce.project.service.util.Utility;
import com.ecommerce.project.util.AuthUtil;
import com.ecommerce.project.util.Money;
import com.ecommerce.project.util.Pagination;
import lombok.RequiredArgsConstructor;
import org.modelmapper.ModelMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@Service
@Transactional
@RequiredArgsConstructor
public class ProductServiceImpl implements ProductService {
    private static final String AUDIT_TYPE = "PRODUCT";
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private final CartRepository cartRepository;
    private final CartService cartService;
    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;
    private final ModelMapper modelMapper;
    private final FileService fileService;
    private final AuthUtil authUtil;
    private final AuditService auditService;
    private final PricingService pricingService;

    @Value("${image.base.url}")
    private String imageBaseUrl;

    @Override
    public ProductDTO addProduct(ProductDTO productDTO, Long categoryId) {
        Category savedCategory = categoryRepository.findById(categoryId)
                .orElseThrow(() -> new ResourceNotFoundException("Category", "categoryId", categoryId));
        validateProductInput(productDTO);

        if(productRepository.findByProductName(productDTO.getProductName()) != null){
            throw new APIException(String.format("Product with name %s already exists", productDTO.getProductName()));
        }

        Product product = new Product();
        applyEditableFields(product, productDTO);
        product.setImage("default.png");
        product.setCategory(savedCategory);
        product.setCreatedBy(authUtil.loggedUser());
        product.setActive(true);

        ProductDTO saved = toDto(productRepository.save(product));
        auditService.record("CREATE", AUDIT_TYPE, saved.getProductId(), "Created " + saved.getProductName(), null, saved);
        return saved;
    }

    @Override
    @Transactional(readOnly = true)
    public ProductResponse getAllProducts(Integer pageNumber, Integer pageSize, String sortBy, String sortDir,
                                          String keyword, String category, boolean includeInactive) {
        Pageable pageable = Pagination.fromOneBased(pageNumber, pageSize, Pagination.sort(sortBy, sortDir));
        Specification<Product> spec = getProductSpecification(keyword, category);
        if (!includeInactive) {
            spec = spec.and((root, query, cb) -> cb.isTrue(root.get("active")));
        }
        return toResponse(productRepository.findAll(spec, pageable));
    }

    private  Specification<Product> getProductSpecification(String keyword, String category) {
        Specification<Product> spec = (root, query, cb) -> cb.conjunction();
        if(keyword != null && !keyword.isEmpty()){
            spec = spec.and((root, query, criteriaBuilder) ->
                    criteriaBuilder.like(criteriaBuilder.lower(root.get("productName")), "%" + keyword.toLowerCase() + "%"));
        }

        if(category != null && !category.isEmpty()){
            spec = spec.and((root, query, criteriaBuilder) ->
                    criteriaBuilder.equal(
                            criteriaBuilder.lower(root.get("category").get("categoryName")),
                            category.toLowerCase()
                    ));
        }
        return spec;
    }

    private String constructImage(String imageName){
        if (imageName == null || imageName.startsWith("http")) {
            return imageName;
        }
        return imageBaseUrl.endsWith("/") ? imageBaseUrl + imageName: imageBaseUrl + "/" + imageName;
    }

    @Override
    @Transactional(readOnly = true)
    public ProductResponse getProductByCategory(Long categoryId, Integer pageNumber, Integer pageSize, String sortBy, String sortDir) {
        Category category = categoryRepository.findById(categoryId)
                .orElseThrow(() -> new ResourceNotFoundException("Category", "categoryId", categoryId));

        Pageable pageDetails = Pagination.fromOneBased(pageNumber, pageSize, Pagination.sort(sortBy, sortDir));
        return toResponse(productRepository.findByCategoryAndActiveTrue(category, pageDetails));
    }

    @Override
    @Transactional(readOnly = true)
    public ProductResponse getProductsByKeyword(String keyword, Integer pageNumber, Integer pageSize, String sortBy, String sortDir) {
        Pageable pageable = Pagination.fromOneBased(pageNumber, pageSize, Pagination.sort(sortBy, sortDir));
        return toResponse(productRepository.findByProductNameLikeIgnoreCaseAndActiveTrue("%" + keyword + "%", pageable));
    }

    @Override
    public ProductDTO updateProduct(ProductDTO productDTO, Long productId) {
        Product productFromDb = findProduct(productId);
        validateProductInput(productDTO);
        Product sameName = productRepository.findByProductName(productDTO.getProductName());
        if (sameName != null && !sameName.getProductId().equals(productId)) {
            throw new APIException(String.format("Product with name %s already exists", productDTO.getProductName()));
        }
        ProductDTO before = toDto(productFromDb);

        applyEditableFields(productFromDb, productDTO);
        Product savedProduct =  productRepository.save(productFromDb);

        // Re-price the product in every cart that holds it.
        List<Cart> carts = cartRepository.findCartsByProductId(productId);
        carts.forEach(cart -> cartService.updateProductInCart(cart.getCartId(), productId));

        ProductDTO after = toDto(savedProduct);
        auditService.record("UPDATE", AUDIT_TYPE, productId, "Updated " + after.getProductName(), before, after);
        return after;
    }

    @Override
    public ProductDTO setActive(Long productId, boolean active) {
        Product product = findProduct(productId);
        if (product.isActive() == active) {
            return toDto(product);
        }
        ProductDTO before = toDto(product);
        product.setActive(active);
        if (!active) {
            List<Cart> carts = cartRepository.findCartsByProductId(productId);
            carts.forEach(cart -> cartService.deleteProductFromCart(cart.getCartId(), productId));
        }
        ProductDTO after = toDto(productRepository.save(product));
        auditService.record(active ? "ACTIVATE" : "DEACTIVATE", AUDIT_TYPE, productId,
                (active ? "Activated " : "Deactivated ") + product.getProductName(), before, after);
        return after;
    }

    @Override
    public ProductDTO updateProductImage(Long productId, MultipartFile file) throws IOException {
        Product productFromDb = findProduct(productId);
        String oldImage = productFromDb.getImage();
        String oldPublicId = productFromDb.getImagePublicId();

        FileService.UploadedImage uploaded = fileService.uploadImage(file);
        productFromDb.setImage(uploaded.url());
        productFromDb.setImagePublicId(uploaded.publicId());
        Product saved = productRepository.save(productFromDb);

        deleteImageAfterCommit(oldPublicId);
        auditService.record("IMAGE_CHANGE", AUDIT_TYPE, productId, "Changed image of " + saved.getProductName(),
                Map.of("image", String.valueOf(oldImage)), Map.of("image", uploaded.url()));
        return toDto(saved);
    }

    /**
     * Removes an image from Cloudinary only once the database change is committed, so a
     * failed change keeps its image.
     */
    private void deleteImageAfterCommit(String publicId) {
        if (publicId == null) {
            return;
        }
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    fileService.deleteImage(publicId);
                }
            });
        } else {
            fileService.deleteImage(publicId);
        }
    }

    private Product findProduct(Long productId){
        return productRepository.findById(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Product", "productId", productId));
    }

    private static void applyEditableFields(Product product, ProductDTO dto) {
        product.setProductName(dto.getProductName().trim());
        product.setDescription(dto.getDescription());
        product.setQuantity(dto.getQuantity());
        product.setPrice(Money.of(dto.getPrice()));
        product.setDiscount(discountOf(dto));
        product.setSpecialPrice(Money.discounted(product.getPrice(), product.getDiscount()));
    }

    private ProductDTO toDto(Product product) {
        return toDto(product, pricingService.snapshot());
    }

    private ProductDTO toDto(Product product, PricingService.Snapshot pricing) {
        ProductDTO productDTO = modelMapper.map(product, ProductDTO.class);
        productDTO.setImage(constructImage(product.getImage()));
        productDTO.setActive(product.isActive());
        PricingService.Price price = pricing.priceOf(product);
        productDTO.setSalePrice(price.unitPrice());
        productDTO.setSaleDiscount(price.discountPercent());
        productDTO.setPromotionName(price.promotion() == null ? null : price.promotion().getName());
        return productDTO;
    }

    private ProductResponse toResponse(Page<Product> products) {
        PricingService.Snapshot pricing = pricingService.snapshot();
        List<ProductDTO> productDTOs = products.getContent().stream().map(product -> toDto(product, pricing)).toList();
        return Utility.getProductResponse(productDTOs, products);
    }

    private static void validateProductInput(ProductDTO productDTO) {
        if (productDTO.getProductName() == null || productDTO.getProductName().isBlank()) {
            throw new APIException("Product name is required");
        }
        if (productDTO.getPrice() == null || productDTO.getPrice().signum() < 0) {
            throw new APIException("Price must be zero or more");
        }
        if (productDTO.getQuantity() == null || productDTO.getQuantity() < 0) {
            throw new APIException("Quantity must be zero or more");
        }
        BigDecimal discount = discountOf(productDTO);
        if (discount.signum() < 0 || discount.compareTo(HUNDRED) > 0) {
            throw new APIException("Discount must be between 0 and 100");
        }
    }

    private static BigDecimal discountOf(ProductDTO productDTO) {
        return Money.of(productDTO.getDiscount());
    }
}
