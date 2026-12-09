package com.example.inventory.repository;

import com.example.inventory.entity.Warehouse;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

/**
 * Data access for {@link Warehouse}.
 */
public interface WarehouseRepository extends JpaRepository<Warehouse, Long> {

    /**
     * @param code warehouse code
     * @return {@code true} if the code is taken
     */
    boolean existsByCode(String code);

    /**
     * @param code warehouse code
     * @param id   id of the warehouse being updated
     * @return {@code true} if another warehouse has that code
     */
    boolean existsByCodeAndIdNot(String code, Long id);

    /**
     * Derived query with a fixed sort in the method name.
     *
     * @param city city (case-insensitive)
     * @return warehouses in that city, ordered by code
     */
    List<Warehouse> findByCityIgnoreCaseOrderByCodeAsc(String city);

    /**
     * Derived query with a <b>pessimistic write lock</b> on the warehouse row. Stock receipts lock the
     * warehouse first so that two concurrent receipts cannot both pass the capacity check.
     *
     * @param id warehouse id
     * @return the locked warehouse, if it exists
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Warehouse> findWithLockById(Long id);
}
