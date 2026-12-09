package com.example.inventory.service;

import com.example.inventory.dto.PageResponse;
import com.example.inventory.dto.StockAdjustmentRequest;
import com.example.inventory.dto.StockItemResponse;
import com.example.inventory.dto.StockMovementFilter;
import com.example.inventory.dto.StockMovementResponse;
import com.example.inventory.dto.StockReceiveRequest;
import com.example.inventory.dto.StockTransferRequest;
import com.example.inventory.entity.MovementType;
import com.example.inventory.entity.Product;
import com.example.inventory.entity.ProductStatus;
import com.example.inventory.entity.StockItem;
import com.example.inventory.entity.StockMovement;
import com.example.inventory.entity.Warehouse;
import com.example.inventory.exception.ConflictException;
import com.example.inventory.exception.InsufficientStockException;
import com.example.inventory.exception.InvalidReferenceException;
import com.example.inventory.exception.PreconditionFailedException;
import com.example.inventory.exception.PreconditionRequiredException;
import com.example.inventory.exception.ResourceNotFoundException;
import com.example.inventory.mapper.InventoryMapper;
import com.example.inventory.repository.ProductRepository;
import com.example.inventory.repository.StockItemRepository;
import com.example.inventory.repository.StockMovementRepository;
import com.example.inventory.repository.StockMovementSpecifications;
import com.example.inventory.repository.WarehouseRepository;
import com.example.inventory.util.ETags;
import com.example.inventory.util.LogSanitizer;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Stock movements: <b>receive</b> (goods in), <b>issue</b> (goods out), <b>transfer</b> and
 * <b>adjust</b>, plus the stock and journal queries.
 *
 * <p><b>Locking strategy</b></p>
 * <ul>
 *   <li>receive / issue / transfer use <b>pessimistic locks</b> ({@code SELECT ... FOR UPDATE}) on the
 *       rows they change. Locks are always taken in the same order (warehouse row first, then stock rows by
 *       ascending warehouse id), which prevents deadlocks between concurrent transfers.</li>
 *   <li>adjust uses <b>optimistic locking</b>: the client must send the stock item's ETag in
 *       {@code If-Match}; the {@code @Version} column catches any change made in between (HTTP 412/409).</li>
 * </ul>
 */
@Service
@Transactional(readOnly = true)
public class InventoryService {

    private static final Logger log = LoggerFactory.getLogger(InventoryService.class);

    private final ProductRepository products;
    private final WarehouseRepository warehouses;
    private final StockItemRepository stock;
    private final StockMovementRepository movements;

    /**
     * @param products   product repository
     * @param warehouses warehouse repository
     * @param stock      stock item repository
     * @param movements  stock movement repository
     */
    public InventoryService(ProductRepository products, WarehouseRepository warehouses, StockItemRepository stock,
                            StockMovementRepository movements) {
        this.products = products;
        this.warehouses = warehouses;
        this.stock = stock;
        this.movements = movements;
    }

    // ------------------------------------------------------------------ movements

    /**
     * Goods in: adds units to a warehouse, creating the stock row if needed, and records an IN movement.
     *
     * @param request  product, warehouse, quantity
     * @param operator optional operator name from the {@code X-Operator} header
     * @return the recorded movement
     * @throws ConflictException          if the product is discontinued or the warehouse inactive
     * @throws InsufficientStockException if the warehouse capacity would be exceeded
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public StockMovementResponse receive(StockReceiveRequest request, String operator) {
        Product product = activeProduct(request.productId());
        Warehouse warehouse = lockedActiveWarehouse(request.warehouseId(), "warehouseId");
        ensureCapacity(warehouse, request.quantity());

        StockItem item = lockOrCreate(product, warehouse);
        item.setQuantity(item.getQuantity() + request.quantity());

        StockMovement m = record(product, MovementType.IN, null, warehouse, request.quantity(),
                request.reference(), request.note(), operator);
        log.info("Received {} x {} into {}", request.quantity(), product.getSku(), warehouse.getCode());
        return InventoryMapper.toResponse(m);
    }

    /**
     * Several receipts in <b>one transaction</b>: all are booked or none.
     *
     * @param requests receipts
     * @param operator optional operator name
     * @return the recorded movements in request order
     */
    @Transactional
    public List<StockMovementResponse> receiveAll(List<StockReceiveRequest> requests, String operator) {
        List<StockMovementResponse> result = new ArrayList<>(requests.size());
        for (StockReceiveRequest r : requests) {
            result.add(receive(r, operator));   // self-call: runs inside this method's transaction
        }
        return result;
    }

    /**
     * Goods out: removes units from a warehouse and records an OUT movement.
     *
     * @param request  product, warehouse, quantity
     * @param operator optional operator name
     * @return the recorded movement
     * @throws InsufficientStockException if fewer units are available
     */
    @Transactional
    public StockMovementResponse issue(StockReceiveRequest request, String operator) {
        Product product = product(request.productId());
        Warehouse warehouse = activeWarehouse(request.warehouseId(), "warehouseId");
        StockItem item = stock.findForUpdate(product.getId(), warehouse.getId())
                .orElseThrow(() -> new InsufficientStockException("No stock of " + product.getSku() + " in "
                        + warehouse.getCode()));
        take(item, request.quantity());

        StockMovement m = record(product, MovementType.OUT, warehouse, null, request.quantity(),
                request.reference(), request.note(), operator);
        return InventoryMapper.toResponse(m);
    }

    /**
     * Moves units between two warehouses atomically.
     *
     * @param request  product, source, target, quantity
     * @param operator optional operator name
     * @return the recorded TRANSFER movement
     */
    @Transactional
    public StockMovementResponse transfer(StockTransferRequest request, String operator) {
        Product product = product(request.productId());
        Warehouse from = activeWarehouse(request.fromWarehouseId(), "fromWarehouseId");
        Warehouse to = lockedActiveWarehouse(request.toWarehouseId(), "toWarehouseId");
        ensureCapacity(to, request.quantity());

        // lock both stock rows in ascending warehouse-id order (deadlock prevention)
        StockItem source;
        StockItem target;
        if (from.getId() < to.getId()) {
            source = stock.findForUpdate(product.getId(), from.getId()).orElse(null);
            target = lockOrCreate(product, to);
        } else {
            target = lockOrCreate(product, to);
            source = stock.findForUpdate(product.getId(), from.getId()).orElse(null);
        }
        if (source == null) {
            throw new InsufficientStockException("No stock of " + product.getSku() + " in " + from.getCode());
        }
        take(source, request.quantity());
        target.setQuantity(target.getQuantity() + request.quantity());

        StockMovement m = record(product, MovementType.TRANSFER, from, to, request.quantity(),
                request.reference(), request.note(), operator);
        return InventoryMapper.toResponse(m);
    }

    /**
     * Sets a counted quantity (stock-take) with <b>optimistic locking</b>.
     *
     * @param stockItemId stock item id
     * @param request     counted quantity and reason
     * @param ifMatch     required {@code If-Match} with the item's ETag
     * @param operator    optional operator name
     * @return the updated stock item (with its new version)
     * @throws PreconditionRequiredException if {@code If-Match} is missing (428)
     * @throws PreconditionFailedException   if the item changed since the client read it (412)
     */
    @Transactional
    public StockItemResponse adjust(Long stockItemId, StockAdjustmentRequest request, String ifMatch,
                                    String operator) {
        Long expected = ETags.parseIfMatch(ifMatch);
        if (expected == null) {
            throw new PreconditionRequiredException(
                    "Stock adjustments require an If-Match header with the stock item's ETag");
        }
        StockItem item = stock.findWithDetailsById(stockItemId)
                .orElseThrow(() -> new ResourceNotFoundException("Stock item", stockItemId));
        if (!expected.equals(item.getVersion())) {
            throw new PreconditionFailedException(expected, item.getVersion());
        }
        int delta = request.quantity() - item.getQuantity();
        item.setQuantity(request.quantity());
        // saveAndFlush runs "UPDATE ... WHERE id = ? AND version = ?" now; if another transaction changed the
        // row in the meantime, no row matches and ObjectOptimisticLockingFailureException (409) is thrown.
        stock.saveAndFlush(item);

        Warehouse w = item.getWarehouse();
        record(item.getProduct(), MovementType.ADJUSTMENT, delta < 0 ? w : null, delta < 0 ? null : w, delta,
                null, request.reason(), operator);
        return InventoryMapper.toResponse(item);
    }

    // ------------------------------------------------------------------ queries

    /**
     * @param id stock item id
     * @return the stock item
     */
    public StockItemResponse stockItem(Long id) {
        return stock.findWithDetailsById(id).map(InventoryMapper::toResponse)
                .orElseThrow(() -> new ResourceNotFoundException("Stock item", id));
    }

    /**
     * @param productId    optional product filter
     * @param warehouseId  optional warehouse filter
     * @param minQuantity  optional minimum quantity
     * @param belowReorder optional: only rows below the product's re-order level
     * @return matching stock rows (Criteria API search)
     */
    public List<StockItemResponse> searchStock(Long productId, Long warehouseId, Integer minQuantity,
                                               Boolean belowReorder) {
        return stock.search(productId, warehouseId, minQuantity, belowReorder).stream()
                .map(InventoryMapper::toResponse).toList();
    }

    /**
     * @param filter   optional filters (Specifications)
     * @param pageable page, size and sort
     * @return one page of movements
     */
    public PageResponse<StockMovementResponse> movements(StockMovementFilter filter, Pageable pageable) {
        return PageResponse.of(movements.findAll(StockMovementSpecifications.matching(filter), pageable),
                InventoryMapper::toResponse);
    }

    /**
     * @param id movement id
     * @return the movement
     */
    public StockMovementResponse movement(Long id) {
        return movements.findWithProductById(id).map(InventoryMapper::toResponse)
                .orElseThrow(() -> new ResourceNotFoundException("Stock movement", id));
    }

    /**
     * Bulk delete of old journal entries ({@code CriteriaDelete}).
     *
     * @param before exclusive cutoff
     * @return number of movements deleted
     */
    @Transactional
    public int purgeMovements(Instant before) {
        if (before.isAfter(Instant.now())) {
            throw new ConflictException("'before' must not be in the future");
        }
        return movements.purgeOlderThan(before);
    }

    // ------------------------------------------------------------------ helpers

    private StockItem lockOrCreate(Product product, Warehouse warehouse) {
        return stock.findForUpdate(product.getId(), warehouse.getId())
                .orElseGet(() -> stock.saveAndFlush(new StockItem(product, warehouse, 0)));
    }

    private static void take(StockItem item, int quantity) {
        if (item.getQuantity() < quantity) {
            throw new InsufficientStockException("Only " + item.getQuantity() + " unit(s) available, "
                    + quantity + " requested");
        }
        item.setQuantity(item.getQuantity() - quantity);
    }

    private void ensureCapacity(Warehouse warehouse, int quantity) {
        long used = stock.totalUnitsInWarehouse(warehouse.getId());
        if (used + quantity > warehouse.getCapacity()) {
            throw new InsufficientStockException("Warehouse " + warehouse.getCode() + " has room for "
                    + Math.max(0, warehouse.getCapacity() - used) + " more unit(s)");
        }
    }

    private StockMovement record(Product product, MovementType type, Warehouse from, Warehouse to, int quantity,
                                 String reference, String note, String operator) {
        StockMovement m = new StockMovement(product, type, from, to, quantity);
        m.setReference(reference);
        m.setNote(note);
        m.setPerformedBy(operator == null ? null : LogSanitizer.sanitize(operator.strip()));
        return movements.save(m);
    }

    private Product product(Long id) {
        return products.findById(id).orElseThrow(() -> new InvalidReferenceException("productId", id));
    }

    private Product activeProduct(Long id) {
        Product p = product(id);
        if (p.getStatus() != ProductStatus.ACTIVE) {
            throw new ConflictException("Product " + p.getSku() + " is " + p.getStatus() + " and cannot be received");
        }
        return p;
    }

    private Warehouse activeWarehouse(Long id, String field) {
        return ensureActive(warehouses.findById(id).orElseThrow(() -> new InvalidReferenceException(field, id)));
    }

    private Warehouse lockedActiveWarehouse(Long id, String field) {
        return ensureActive(warehouses.findWithLockById(id)
                .orElseThrow(() -> new InvalidReferenceException(field, id)));
    }

    private static Warehouse ensureActive(Warehouse w) {
        if (!w.isActive()) {
            throw new ConflictException("Warehouse " + w.getCode() + " is inactive");
        }
        return w;
    }
}
