package com.ecommerce.project.service;

import com.ecommerce.project.payload.ProductDTO;
import com.ecommerce.project.payload.ProductResponse;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

public interface ProductService {
    ProductDTO addProduct(ProductDTO productDTO, Long categoryId);

    /** Shop listing (active products only) or, with includeInactive, the admin listing. */
    ProductResponse getAllProducts(Integer pageNumber, Integer pageSize, String sortBy, String sortDir,
                                   String keyword, String category, boolean includeInactive);

    ProductResponse getProductByCategory(Long categoryId, Integer pageNumber, Integer pageSize, String sortBy, String sortDir);
    ProductResponse getProductsByKeyword(String keyword, Integer pageNumber, Integer pageSize, String sortBy, String sortDir);

    ProductDTO updateProduct(ProductDTO productDTO, Long productId);

    /**
     * Products are never hard-deleted (orders and finance refer to them). Deactivating hides
     * the product from the shop and removes it from carts; activating brings it back.
     */
    ProductDTO setActive(Long productId, boolean active);

    ProductDTO updateProductImage(Long productId, MultipartFile file) throws IOException;
}
