package com.example.inventory.service;

import com.example.inventory.dto.StockItemResponse;
import com.example.inventory.dto.WarehouseRequest;
import com.example.inventory.dto.WarehouseResponse;
import com.example.inventory.entity.Warehouse;
import com.example.inventory.exception.ConflictException;
import com.example.inventory.exception.ResourceNotFoundException;
import com.example.inventory.mapper.InventoryMapper;
import com.example.inventory.util.ETags;
import com.example.inventory.repository.StockItemRepository;
import com.example.inventory.repository.WarehouseRepository;
import java.util.List;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Business logic for warehouses.
 */
@Service
@Transactional(readOnly = true)
public class WarehouseService {

    private final WarehouseRepository warehouses;
    private final StockItemRepository stock;

    /**
     * @param warehouses warehouse repository
     * @param stock      stock item repository
     */
    public WarehouseService(WarehouseRepository warehouses, StockItemRepository stock) {
        this.warehouses = warehouses;
        this.stock = stock;
    }

    /**
     * @param city optional city filter
     * @return warehouses ordered by code
     */
    public List<WarehouseResponse> list(String city) {
        List<Warehouse> result = city == null || city.isBlank()
                ? warehouses.findAll(Sort.by("code"))
                : warehouses.findByCityIgnoreCaseOrderByCodeAsc(city.trim());
        return result.stream().map(InventoryMapper::toResponse).toList();
    }

    /**
     * @param id warehouse id
     * @return the warehouse
     */
    public WarehouseResponse get(Long id) {
        return InventoryMapper.toResponse(find(id));
    }

    /**
     * @param request new warehouse
     * @return the created warehouse
     */
    @Transactional
    public WarehouseResponse create(WarehouseRequest request) {
        if (warehouses.existsByCode(request.code())) {
            throw new ConflictException("Warehouse code '" + request.code() + "' already exists");
        }
        Warehouse w = new Warehouse(request.code(), request.name(), request.city(), request.capacity());
        w.setActive(request.active() == null || request.active());
        return InventoryMapper.toResponse(warehouses.saveAndFlush(w));
    }

    /**
     * @param id      warehouse id
     * @param request new values
     * @param ifMatch optional {@code If-Match}
     * @return the updated warehouse
     */
    @Transactional
    public WarehouseResponse update(Long id, WarehouseRequest request, String ifMatch) {
        Warehouse w = find(id);
        ETags.checkIfMatch(ifMatch, w.getVersion());
        if (warehouses.existsByCodeAndIdNot(request.code(), id)) {
            throw new ConflictException("Warehouse code '" + request.code() + "' already exists");
        }
        long units = stock.totalUnitsInWarehouse(id);
        if (request.capacity() < units) {
            throw new ConflictException("Capacity " + request.capacity() + " is below the " + units
                    + " units already stored");
        }
        w.setCode(request.code());
        w.setName(request.name());
        w.setCity(request.city());
        w.setCapacity(request.capacity());
        w.setActive(request.active() == null || request.active());
        return InventoryMapper.toResponse(warehouses.saveAndFlush(w));
    }

    /**
     * @param id warehouse id
     * @throws ConflictException if it holds stock rows
     */
    @Transactional
    public void delete(Long id) {
        Warehouse w = find(id);
        if (stock.existsByWarehouseId(id)) {
            throw new ConflictException("Warehouse " + id + " still has stock records");
        }
        warehouses.delete(w);
    }

    /**
     * Nested resource {@code /warehouses/{id}/stock}.
     *
     * @param id           warehouse id
     * @param minQuantity  optional minimum quantity
     * @param belowReorder optional: only rows below the product's re-order level
     * @return stock rows of the warehouse
     */
    public List<StockItemResponse> stock(Long id, Integer minQuantity, Boolean belowReorder) {
        find(id);
        return stock.search(null, id, minQuantity, belowReorder).stream().map(InventoryMapper::toResponse).toList();
    }

    private Warehouse find(Long id) {
        return warehouses.findById(id).orElseThrow(() -> new ResourceNotFoundException("Warehouse", id));
    }
}
