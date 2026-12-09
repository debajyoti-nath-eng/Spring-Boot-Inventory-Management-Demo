package com.example.inventory.repository;

import com.example.inventory.entity.StockMovement;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaDelete;
import jakarta.persistence.criteria.Root;
import java.time.Instant;

/**
 * Criteria API implementation of {@link StockMovementRepositoryCustom}.
 */
public class StockMovementRepositoryImpl implements StockMovementRepositoryCustom {

    @PersistenceContext
    private EntityManager em;

    /** Used by Spring. */
    public StockMovementRepositoryImpl() {
    }

    @Override
    public int purgeOlderThan(Instant cutoff) {
        CriteriaBuilder cb = em.getCriteriaBuilder();
        CriteriaDelete<StockMovement> delete = cb.createCriteriaDelete(StockMovement.class);
        Root<StockMovement> m = delete.from(StockMovement.class);
        // DELETE FROM stock_movement WHERE occurred_at < ?
        delete.where(cb.lessThan(m.get("occurredAt"), cutoff));
        return em.createQuery(delete).executeUpdate();
    }
}
