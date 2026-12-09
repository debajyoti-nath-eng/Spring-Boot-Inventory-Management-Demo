package com.example.inventory.service;

import com.example.inventory.dto.CategoryRequest;
import com.example.inventory.dto.CategoryResponse;
import com.example.inventory.dto.PageResponse;
import com.example.inventory.dto.ProductResponse;
import com.example.inventory.entity.Category;
import com.example.inventory.exception.ConflictException;
import com.example.inventory.exception.ResourceNotFoundException;
import com.example.inventory.mapper.InventoryMapper;
import com.example.inventory.repository.CategoryRepository;
import com.example.inventory.repository.ProductRepository;
import com.example.inventory.util.ETags;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Business logic for categories.
 *
 * <p><b>Spring feature: {@code @Transactional}.</b> On the class with {@code readOnly = true}: every public
 * method runs in a read-only transaction (Hibernate skips dirty checking, the driver may route to a
 * replica). Methods that write override it with a plain {@code @Transactional}. A
 * {@code RuntimeException} rolls the transaction back.</p>
 */
@Service
@Transactional(readOnly = true)
public class CategoryService {

    private static final String CATEGORY = "Category";

    private final CategoryRepository categories;
    private final ProductRepository products;

    /**
     * Constructor injection (no {@code @Autowired} needed with a single constructor).
     *
     * @param categories category repository
     * @param products   product repository
     */
    public CategoryService(CategoryRepository categories, ProductRepository products) {
        this.categories = categories;
        this.products = products;
    }

    /**
     * @param pageable page, size and sort
     * @return one page of categories
     */
    public PageResponse<CategoryResponse> list(Pageable pageable) {
        return PageResponse.of(categories.findAll(pageable), c -> InventoryMapper.toResponse(c, null));
    }

    /**
     * @param id category id
     * @return the category with its product count
     * @throws ResourceNotFoundException if it does not exist
     */
    public CategoryResponse get(Long id) {
        Category c = find(id);
        return InventoryMapper.toResponse(c, categories.countProducts(id));
    }

    /**
     * @param request new category
     * @return the created category
     * @throws ConflictException if the name is taken
     */
    @Transactional
    public CategoryResponse create(CategoryRequest request) {
        if (categories.existsByNameIgnoreCase(request.name())) {
            throw new ConflictException("A category named '" + request.name() + "' already exists");
        }
        Category saved = categories.saveAndFlush(new Category(request.name(), request.description()));
        return InventoryMapper.toResponse(saved, 0L);
    }

    /**
     * Full update ({@code PUT}).
     *
     * @param id      category id
     * @param request new values
     * @param ifMatch optional {@code If-Match} header
     * @return the updated category
     */
    @Transactional
    public CategoryResponse update(Long id, CategoryRequest request, String ifMatch) {
        Category c = find(id);
        ETags.checkIfMatch(ifMatch, c.getVersion());
        if (categories.existsByNameIgnoreCaseAndIdNot(request.name(), id)) {
            throw new ConflictException("A category named '" + request.name() + "' already exists");
        }
        c.setName(request.name());
        c.setDescription(request.description());
        categories.saveAndFlush(c);   // flush now so the response carries the incremented version
        return InventoryMapper.toResponse(c, categories.countProducts(id));
    }

    /**
     * @param id category id
     * @throws ConflictException if products still use it
     */
    @Transactional
    public void delete(Long id) {
        Category c = find(id);
        long count = categories.countProducts(id);
        if (count > 0) {
            throw new ConflictException("Category " + id + " still has " + count + " product(s)");
        }
        categories.delete(c);
    }

    /**
     * Nested resource {@code /categories/{id}/products}.
     *
     * @param id       category id
     * @param pageable page, size and sort
     * @return one page of the category's products
     */
    public PageResponse<ProductResponse> products(Long id, Pageable pageable) {
        find(id);
        return PageResponse.of(products.findByCategoryId(id, pageable), InventoryMapper::toListItem);
    }

    private Category find(Long id) {
        return categories.findById(id).orElseThrow(() -> new ResourceNotFoundException(CATEGORY, id));
    }
}
