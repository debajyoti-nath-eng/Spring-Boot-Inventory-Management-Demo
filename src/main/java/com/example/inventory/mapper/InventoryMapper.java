package com.example.inventory.mapper;

import com.example.inventory.dto.CategoryResponse;
import com.example.inventory.dto.ProductResponse;
import com.example.inventory.dto.StockItemResponse;
import com.example.inventory.dto.StockMovementResponse;
import com.example.inventory.dto.SupplierResponse;
import com.example.inventory.dto.WarehouseResponse;
import com.example.inventory.entity.Category;
import com.example.inventory.entity.Product;
import com.example.inventory.entity.StockItem;
import com.example.inventory.entity.StockMovement;
import com.example.inventory.entity.Supplier;
import com.example.inventory.entity.Warehouse;
import java.util.Comparator;
import java.util.List;

/**
 * Converts entities to API response DTOs.
 *
 * <p><b>Why DTOs?</b> Returning entities directly would (1) expose internal columns, (2) trigger lazy
 * loading during JSON serialisation (which fails because {@code open-in-view} is off) and (3) tie the API
 * contract (the RAML) to the database layout. Mapping by hand keeps it explicit; libraries such as
 * MapStruct generate the same code.</p>
 *
 * <p>All methods must be called inside a transaction when they touch lazy associations; services do that.</p>
 */
public final class InventoryMapper {

    private InventoryMapper() {
    }

    /**
     * @param c            category
     * @param productCount number of products, or {@code null} when not computed
     * @return response DTO
     */
    public static CategoryResponse toResponse(Category c, Long productCount) {
        return new CategoryResponse(c.getId(), c.getName(), c.getDescription(), productCount, c.getVersion(),
                c.getCreatedAt(), c.getUpdatedAt());
    }

    /**
     * @param s supplier
     * @return response DTO
     */
    public static SupplierResponse toResponse(Supplier s) {
        return new SupplierResponse(s.getId(), s.getCode(), s.getName(), s.getEmail(), s.getPhone(), s.isActive(),
                s.getVersion());
    }

    /**
     * @param w warehouse
     * @return response DTO
     */
    public static WarehouseResponse toResponse(Warehouse w) {
        return new WarehouseResponse(w.getId(), w.getCode(), w.getName(), w.getCity(), w.getCapacity(),
                w.isActive(), w.getVersion());
    }

    /**
     * Full product including its suppliers (for single-product endpoints).
     *
     * @param p product (category and suppliers must be loaded or loadable)
     * @return response DTO
     */
    public static ProductResponse toResponse(Product p) {
        List<ProductResponse.SupplierRef> suppliers = p.getSuppliers().stream()
                .sorted(Comparator.comparing(Supplier::getCode))
                .map(s -> new ProductResponse.SupplierRef(s.getId(), s.getCode(), s.getName()))
                .toList();
        return build(p, suppliers);
    }

    /**
     * Product without suppliers (for lists: avoids one extra query per product).
     *
     * @param p product (category must be loaded or loadable)
     * @return response DTO with {@code suppliers == null}
     */
    public static ProductResponse toListItem(Product p) {
        return build(p, null);
    }

    private static ProductResponse build(Product p, List<ProductResponse.SupplierRef> suppliers) {
        return new ProductResponse(p.getId(), p.getSku(), p.getName(), p.getDescription(), p.getUnitPrice(),
                p.getReorderLevel(), p.getStatus(), p.getCategory().getId(), p.getCategory().getName(), suppliers,
                p.getVersion(), p.getCreatedAt(), p.getUpdatedAt(), p.getCreatedBy(), p.getLastModifiedBy());
    }

    /**
     * @param s stock item (product and warehouse must be loaded or loadable)
     * @return response DTO
     */
    public static StockItemResponse toResponse(StockItem s) {
        return new StockItemResponse(s.getId(), s.getProduct().getId(), s.getProduct().getSku(),
                s.getProduct().getName(), s.getWarehouse().getId(), s.getWarehouse().getCode(), s.getQuantity(),
                s.getVersion(), s.getUpdatedAt());
    }

    /**
     * @param m movement (product must be loaded or loadable)
     * @return response DTO
     */
    public static StockMovementResponse toResponse(StockMovement m) {
        return new StockMovementResponse(m.getId(), m.getType(), m.getProduct().getId(), m.getProduct().getSku(),
                m.getFromWarehouse() == null ? null : m.getFromWarehouse().getId(),
                m.getToWarehouse() == null ? null : m.getToWarehouse().getId(),
                m.getQuantity(), m.getReference(), m.getNote(), m.getPerformedBy(), m.getOccurredAt());
    }
}
