package com.ecommerce.project.controller;

import com.ecommerce.project.config.AppConstants;
import com.ecommerce.project.payload.ProductDTO;
import com.ecommerce.project.payload.ProductResponse;
import com.ecommerce.project.service.ProductService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class ProductController {
    private final ProductService productService;

    // ---- shop (public, active products only) ----

    @GetMapping("/public/products")
    public ResponseEntity<ProductResponse> getAllProducts(
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "category", required = false) String category,
            @RequestParam(value = "pageNumber", defaultValue = AppConstants.PAGE_NUMBER, required = false) Integer pageNumber,
            @RequestParam(value = "pageSize",   defaultValue = AppConstants.PAGE_SIZE,   required = false) Integer pageSize,
            @RequestParam(value = "sortBy",     defaultValue = AppConstants.SORT_PRODUCT_BY, required = false) String sortBy,
            @RequestParam(value = "sortDir",    defaultValue = AppConstants.SORT_DIR,    required = false) String sortDir
    ){
        return ResponseEntity.ok(productService.getAllProducts(pageNumber, pageSize, sortBy, sortDir, keyword, category, false));
    }

    @GetMapping("/public/category/{categoryId}/products")
    public ResponseEntity<ProductResponse> getAllProductsByCategory(@PathVariable Long categoryId,
                                                      @RequestParam(value = "pageNumber", defaultValue = AppConstants.PAGE_NUMBER, required = false) Integer pageNumber,
                                                      @RequestParam(value = "pageSize", defaultValue = AppConstants.PAGE_SIZE, required = false) Integer pageSize,
                                                      @RequestParam(value = "sortBy", defaultValue = AppConstants.SORT_PRODUCT_BY, required = false) String sortBy,
                                                      @RequestParam(value = "sortDir", defaultValue = AppConstants.SORT_DIR, required = false) String sortDir){
        return ResponseEntity.ok(productService.getProductByCategory(categoryId, pageNumber, pageSize, sortBy, sortDir));
    }

    @GetMapping("/public/products/keyword/{keyword}")
    public ResponseEntity<ProductResponse> getProductsByKeyword(@PathVariable String keyword,
                                                  @RequestParam(value = "pageNumber", defaultValue = AppConstants.PAGE_NUMBER, required = false) Integer pageNumber,
                                                  @RequestParam(value = "pageSize", defaultValue = AppConstants.PAGE_SIZE, required = false) Integer pageSize,
                                                  @RequestParam(value = "sortBy", defaultValue = AppConstants.SORT_PRODUCT_BY, required = false) String sortBy,
                                                  @RequestParam(value = "sortDir", defaultValue = AppConstants.SORT_DIR, required = false) String sortDir){
        return ResponseEntity.ok(productService.getProductsByKeyword(keyword, pageNumber, pageSize, sortBy, sortDir));
    }

    // ---- back office ----

    /** All products, including inactive ones unless includeInactive=false. */
    @GetMapping("/admin/products")
    @PreAuthorize("hasAuthority('PRODUCT_READ')")
    public ResponseEntity<ProductResponse> getAllProductsForAdmin(
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "category", required = false) String category,
            @RequestParam(value = "includeInactive", defaultValue = "true") boolean includeInactive,
            @RequestParam(value = "pageNumber", defaultValue = AppConstants.PAGE_NUMBER, required = false) Integer pageNumber,
            @RequestParam(value = "pageSize",   defaultValue = AppConstants.PAGE_SIZE,   required = false) Integer pageSize,
            @RequestParam(value = "sortBy",     defaultValue = AppConstants.SORT_PRODUCT_BY, required = false) String sortBy,
            @RequestParam(value = "sortDir",    defaultValue = AppConstants.SORT_DIR,    required = false) String sortDir
    ){
        return ResponseEntity.ok(productService.getAllProducts(pageNumber, pageSize, sortBy, sortDir, keyword, category, includeInactive));
    }

    @PostMapping("/admin/categories/{categoryId}/product")
    @PreAuthorize("hasAuthority('PRODUCT_WRITE')")
    public ResponseEntity<ProductDTO> addProduct(@RequestBody ProductDTO productDTO, @PathVariable Long categoryId){
        return new ResponseEntity<>(productService.addProduct(productDTO, categoryId), HttpStatus.CREATED);
    }

    @PutMapping("/admin/product/{productId}")
    @PreAuthorize("hasAuthority('PRODUCT_WRITE')")
    public ResponseEntity<ProductDTO> updateProduct(@RequestBody ProductDTO productDTO, @PathVariable Long productId){
        return ResponseEntity.ok(productService.updateProduct(productDTO, productId));
    }

    /** Products are never hard-deleted: this deactivates the product (hidden from the shop, kept for history). */
    @DeleteMapping("/admin/product/{productId}")
    @PreAuthorize("hasAuthority('PRODUCT_WRITE')")
    public ResponseEntity<ProductDTO> deactivateProduct(@PathVariable Long productId){
        return ResponseEntity.ok(productService.setActive(productId, false));
    }

    /** Activate (value=true) or deactivate (value=false) a product. */
    @PutMapping("/admin/product/{productId}/active")
    @PreAuthorize("hasAuthority('PRODUCT_WRITE')")
    public ResponseEntity<ProductDTO> setProductActive(@PathVariable Long productId, @RequestParam("value") boolean active){
        return ResponseEntity.ok(productService.setActive(productId, active));
    }

    @PutMapping("/admin/product/{productId}/image")
    @PreAuthorize("hasAuthority('PRODUCT_WRITE')")
    public ResponseEntity<ProductDTO> updateProductImage(@PathVariable Long productId, @RequestParam(name = "image") MultipartFile file) throws IOException {
        return ResponseEntity.ok(productService.updateProductImage(productId, file));
    }
}
