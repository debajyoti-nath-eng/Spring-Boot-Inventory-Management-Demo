package com.example.inventory.repository;

import com.example.inventory.dto.report.WarehouseValuation;
import com.example.inventory.entity.Product;
import com.example.inventory.entity.StockItem;
import com.example.inventory.entity.Warehouse;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Fetch;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Criteria API implementation of {@link StockItemRepositoryCustom}.
 */
public class StockItemRepositoryImpl implements StockItemRepositoryCustom {

    private static final String QUANTITY = "quantity";

    @PersistenceContext
    private EntityManager em;

    /** Used by Spring. */
    public StockItemRepositoryImpl() {
    }

    @Override
    @SuppressWarnings("unchecked")
    public List<StockItem> search(Long productId, Long warehouseId, Integer minQuantity, Boolean belowReorder) {
        CriteriaBuilder cb = em.getCriteriaBuilder();
        CriteriaQuery<StockItem> query = cb.createQuery(StockItem.class);
        Root<StockItem> si = query.from(StockItem.class);

        // A Fetch can be used as a Join (Hibernate implements both interfaces), so the fetched association
        // can also be filtered and sorted on without joining it a second time.
        Join<StockItem, Product> p = (Join<StockItem, Product>) si.<StockItem, Product>fetch("product");
        Join<StockItem, Warehouse> w = (Join<StockItem, Warehouse>) si.<StockItem, Warehouse>fetch("warehouse");

        List<Predicate> where = new ArrayList<>();
        if (productId != null) {
            where.add(cb.equal(p.get("id"), productId));
        }
        if (warehouseId != null) {
            where.add(cb.equal(w.get("id"), warehouseId));
        }
        if (minQuantity != null) {
            where.add(cb.ge(si.get(QUANTITY), minQuantity));
        }
        if (Boolean.TRUE.equals(belowReorder)) {
            where.add(cb.lt(si.get(QUANTITY), p.get("reorderLevel")));
        }
        query.select(si).where(where.toArray(Predicate[]::new)).orderBy(cb.asc(w.get("code")), cb.asc(p.get("sku")));
        return em.createQuery(query).getResultList();
    }

    @Override
    public List<WarehouseValuation> valuationByWarehouse() {
        CriteriaBuilder cb = em.getCriteriaBuilder();
        CriteriaQuery<WarehouseValuation> query = cb.createQuery(WarehouseValuation.class);
        Root<StockItem> si = query.from(StockItem.class);
        Join<StockItem, Warehouse> w = si.join("warehouse");
        Join<StockItem, Product> p = si.join("product");

        Expression<BigDecimal> lineValue = cb.prod(si.get(QUANTITY).as(BigDecimal.class), p.get("unitPrice"));
        query.select(cb.construct(WarehouseValuation.class,
                        w.get("id"),
                        w.get("code"),
                        cb.count(si),
                        cb.sumAsLong(si.get(QUANTITY)),
                        cb.sum(lineValue)))
                .groupBy(w.get("id"), w.get("code"))
                .orderBy(cb.asc(w.get("code")));
        return em.createQuery(query).getResultList();
    }
}
