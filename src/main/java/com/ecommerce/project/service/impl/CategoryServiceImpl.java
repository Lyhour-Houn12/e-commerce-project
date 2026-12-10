package com.ecommerce.project.service.impl;

import com.ecommerce.project.entity.Category;
import com.ecommerce.project.exception.APIException;
import com.ecommerce.project.exception.ResourceNotFoundException;
import com.ecommerce.project.payload.CategoryDTO;
import com.ecommerce.project.payload.CategoryResponse;
import com.ecommerce.project.repository.CategoryRepository;
import com.ecommerce.project.repository.ProductRepository;
import com.ecommerce.project.repository.PromotionRepository;
import com.ecommerce.project.service.AuditService;
import com.ecommerce.project.service.CategoryService;
import com.ecommerce.project.util.Pagination;
import lombok.RequiredArgsConstructor;
import org.modelmapper.ModelMapper;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional
@RequiredArgsConstructor
public class CategoryServiceImpl implements CategoryService {
    private static final String AUDIT_TYPE = "CATEGORY";

    private final CategoryRepository categoryRepository;
    private final ProductRepository productRepository;
    private final PromotionRepository promotionRepository;
    private final AuditService auditService;
    private final ModelMapper modelMapper;

    @Override
    public CategoryDTO addCategory(CategoryDTO categoryDTO) {
        String name = requireName(categoryDTO);
        if (categoryRepository.findByCategoryName(name) != null) {
            throw new APIException(String.format("Category with name %s already exists", name));
        }
        Category category = new Category();
        category.setCategoryName(name);
        CategoryDTO saved = toDto(categoryRepository.save(category));
        auditService.record("CREATE", AUDIT_TYPE, saved.getCategoryId(), "Created category " + name, null, saved);
        return saved;
    }

    @Override
    @Transactional(readOnly = true)
    public CategoryResponse getAllCategories(Integer pageNumber, Integer pageSize, String sortBy, String sortDir) {
        Pageable pageDetails = Pagination.fromOneBased(pageNumber, pageSize, Pagination.sort(sortBy, sortDir));
        Page<Category> categoryPage = categoryRepository.findAll(pageDetails);
        List<CategoryDTO> categoryDTOS = categoryPage.getContent().stream().map(this::toDto).toList();
        CategoryResponse categoryResponse = new CategoryResponse();
        categoryResponse.setContent(categoryDTOS);
        categoryResponse.setPageNumber(categoryPage.getNumber() + 1);
        categoryResponse.setPageSize(categoryPage.getSize());
        categoryResponse.setTotalElements((int) categoryPage.getTotalElements());
        categoryResponse.setTotalPages(categoryPage.getTotalPages());
        categoryResponse.setFirstPage(categoryPage.isFirst());
        categoryResponse.setLastPage(categoryPage.isLast());
        return categoryResponse;
    }

    @Override
    @Transactional(readOnly = true)
    public CategoryDTO getCategoryById(Long categoryId) {
        return toDto(find(categoryId));
    }

    @Override
    public void deleteCategory(Long categoryId) {
        Category category = find(categoryId);
        if (productRepository.existsByCategory_CategoryId(categoryId)) {
            throw new APIException("Category " + category.getCategoryName()
                    + " still has products. Move or deactivate them first.");
        }
        if (promotionRepository.usesCategory(categoryId)) {
            throw new APIException("Category " + category.getCategoryName()
                    + " is used by a promotion. Remove it from the promotion first.");
        }
        CategoryDTO before = toDto(category);
        categoryRepository.delete(category);
        auditService.record("DELETE", AUDIT_TYPE, categoryId, "Deleted category " + before.getCategoryName(), before, null);
    }

    @Override
    public CategoryDTO updateCategory(CategoryDTO categoryDTO, Long categoryId) {
        Category category = find(categoryId);
        String name = requireName(categoryDTO);
        Category sameName = categoryRepository.findByCategoryName(name);
        if (sameName != null && !sameName.getCategoryId().equals(categoryId)) {
            throw new APIException(String.format("Category with name %s already exists", name));
        }
        CategoryDTO before = toDto(category);
        category.setCategoryName(name);
        CategoryDTO after = toDto(categoryRepository.save(category));
        auditService.record("UPDATE", AUDIT_TYPE, categoryId, "Renamed category " + before.getCategoryName() + " → " + name, before, after);
        return after;
    }

    private Category find(Long categoryId) {
        return categoryRepository.findById(categoryId)
                .orElseThrow(() -> new ResourceNotFoundException("Category", "categoryId", categoryId));
    }

    private static String requireName(CategoryDTO dto) {
        if (dto.getCategoryName() == null || dto.getCategoryName().isBlank()) {
            throw new APIException("Category name is required");
        }
        return dto.getCategoryName().trim();
    }

    private CategoryDTO toDto(Category category) {
        return new CategoryDTO(category.getCategoryId(), category.getCategoryName());
    }
}
