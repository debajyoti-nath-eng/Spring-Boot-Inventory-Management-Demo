package com.example.inventory.repository;

import com.example.inventory.entity.Category;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Data access for {@link Category}.
 *
 * <p><b>Spring Data JPA feature: {@link JpaRepository}.</b> Spring generates the implementation at start-up:
 * {@code save}, {@code findById}, {@code findAll(Pageable)}, {@code deleteById}, {@code count} ... come for
 * free. Methods whose names follow the {@code existsBy/findBy/countBy...} grammar are <em>derived
 * queries</em>: Spring parses the method name and writes the JPQL.</p>
 */
public interface CategoryRepository extends JpaRepository<Category, Long> {

    /**
     * Derived query: {@code select count(c) > 0 from Category c where lower(c.name) = lower(?1)}.
     *
     * @param name name to look for (case-insensitive)
     * @return {@code true} if a category with that name exists
     */
    boolean existsByNameIgnoreCase(String name);

    /**
     * Derived query used on update: is the name taken by <em>another</em> category?
     *
     * @param name name to look for
     * @param id   id of the category being updated
     * @return {@code true} if another category has that name
     */
    boolean existsByNameIgnoreCaseAndIdNot(String name, Long id);

    /**
     * <b>{@code @Query} with JPQL</b>: number of products in a category. JPQL works on entities and fields
     * ({@code Product p}, {@code p.category.id}), not on tables and columns.
     *
     * @param categoryId category id
     * @return product count
     */
    @Query("select count(p) from Product p where p.category.id = :categoryId")
    long countProducts(@Param("categoryId") Long categoryId);
}
