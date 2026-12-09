package com.example.inventory.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.inventory.dto.StockAdjustmentRequest;
import com.example.inventory.dto.StockItemResponse;
import com.example.inventory.dto.StockMovementResponse;
import com.example.inventory.dto.StockReceiveRequest;
import com.example.inventory.dto.StockTransferRequest;
import com.example.inventory.entity.Category;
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
import com.example.inventory.repository.ProductRepository;
import com.example.inventory.repository.StockItemRepository;
import com.example.inventory.repository.StockMovementRepository;
import com.example.inventory.repository.WarehouseRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * <b>Pure unit test</b> of {@link InventoryService} with <b>Mockito</b>: the repositories are mocks
 * ({@code @Mock}) injected into the real service ({@code @InjectMocks}); no Spring context, no database.
 * {@code when(...).thenReturn(...)} programs a mock, {@code verify(...)} checks it was called.
 */
@ExtendWith(MockitoExtension.class)
class InventoryServiceTest {

    @Mock
    private ProductRepository products;
    @Mock
    private WarehouseRepository warehouses;
    @Mock
    private StockItemRepository stock;
    @Mock
    private StockMovementRepository movements;
    @InjectMocks
    private InventoryService service;

    private Product mouse;
    private Warehouse north;
    private Warehouse south;

    static <T> T withId(T entity, long id) {
        ReflectionTestUtils.setField(entity, "id", id);
        return entity;
    }

    @BeforeEach
    void setUp() {
        Category electronics = withId(new Category("Electronics", null), 1);
        mouse = withId(new Product("ELE-1001", "Wireless Mouse", new BigDecimal("24.99"), 50, electronics), 1);
        north = withId(new Warehouse("WH-NORTH", "North", "Kolkata", 1000), 1);
        south = withId(new Warehouse("WH-SOUTH", "South", "Chennai", 100), 2);
    }

    private void movementsAreSaved() {
        when(movements.save(any(StockMovement.class))).thenAnswer(inv -> withId(inv.getArgument(0), 99));
    }

    private static StockReceiveRequest request(int quantity) {
        return new StockReceiveRequest(1L, 1L, quantity, "PO-1", "note");
    }

    @Test
    void receiveCreatesTheStockRowWhenMissingAndRecordsAnInMovement() {
        when(products.findById(1L)).thenReturn(Optional.of(mouse));
        when(warehouses.findWithLockById(1L)).thenReturn(Optional.of(north));
        when(stock.totalUnitsInWarehouse(1L)).thenReturn(0L);
        when(stock.findForUpdate(1L, 1L)).thenReturn(Optional.empty());
        when(stock.saveAndFlush(any(StockItem.class))).thenAnswer(inv -> inv.getArgument(0));
        movementsAreSaved();

        StockMovementResponse m = service.receive(request(10), " alice\n");

        assertThat(m.type()).isEqualTo(MovementType.IN);
        assertThat(m.toWarehouseId()).isEqualTo(1L);
        assertThat(m.fromWarehouseId()).isNull();
        assertThat(m.quantity()).isEqualTo(10);
        assertThat(m.performedBy()).isEqualTo("alice");   // stripped and sanitised
        ArgumentCaptor<StockItem> created = ArgumentCaptor.forClass(StockItem.class);
        verify(stock).saveAndFlush(created.capture());
        assertThat(created.getValue().getQuantity()).isEqualTo(10);
    }

    @Test
    void receiveAddsToAnExistingRow() {
        StockItem item = new StockItem(mouse, north, 5);
        when(products.findById(1L)).thenReturn(Optional.of(mouse));
        when(warehouses.findWithLockById(1L)).thenReturn(Optional.of(north));
        when(stock.findForUpdate(1L, 1L)).thenReturn(Optional.of(item));
        movementsAreSaved();

        List<StockMovementResponse> result = service.receiveAll(List.of(request(10), request(1)), null);

        assertThat(result).hasSize(2);
        assertThat(item.getQuantity()).isEqualTo(16);
        verify(stock, never()).saveAndFlush(any());
    }

    @Test
    void receiveRejectsDiscontinuedProductsInactiveWarehousesAndFullWarehouses() {
        when(products.findById(1L)).thenReturn(Optional.of(mouse));

        mouse.setStatus(ProductStatus.DISCONTINUED);
        assertThatThrownBy(() -> service.receive(request(1), null)).isInstanceOf(ConflictException.class)
                .hasMessageContaining("DISCONTINUED");

        mouse.setStatus(ProductStatus.ACTIVE);
        north.setActive(false);
        when(warehouses.findWithLockById(1L)).thenReturn(Optional.of(north));
        assertThatThrownBy(() -> service.receive(request(1), null)).isInstanceOf(ConflictException.class)
                .hasMessageContaining("inactive");

        north.setActive(true);
        when(stock.totalUnitsInWarehouse(1L)).thenReturn(995L);
        assertThatThrownBy(() -> service.receive(request(10), null)).isInstanceOf(InsufficientStockException.class)
                .hasMessageContaining("room for 5");
    }

    @Test
    void receiveRejectsUnknownReferences() {
        when(products.findById(1L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.receive(request(1), null)).isInstanceOf(InvalidReferenceException.class)
                .hasMessageContaining("productId");

        when(products.findById(1L)).thenReturn(Optional.of(mouse));
        when(warehouses.findWithLockById(1L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.receive(request(1), null)).isInstanceOf(InvalidReferenceException.class)
                .hasMessageContaining("warehouseId");
    }

    @Test
    void issueTakesStockOrFailsWhenInsufficient() {
        StockItem item = new StockItem(mouse, north, 5);
        when(products.findById(1L)).thenReturn(Optional.of(mouse));
        when(warehouses.findById(1L)).thenReturn(Optional.of(north));
        when(stock.findForUpdate(1L, 1L)).thenReturn(Optional.of(item));

        assertThatThrownBy(() -> service.issue(request(6), null)).isInstanceOf(InsufficientStockException.class)
                .hasMessage("Only 5 unit(s) available, 6 requested");

        movementsAreSaved();
        StockMovementResponse m = service.issue(request(5), null);
        assertThat(m.type()).isEqualTo(MovementType.OUT);
        assertThat(m.fromWarehouseId()).isEqualTo(1L);
        assertThat(item.getQuantity()).isZero();
    }

    @Test
    void issueWithoutStockRowFails() {
        when(products.findById(1L)).thenReturn(Optional.of(mouse));
        when(warehouses.findById(1L)).thenReturn(Optional.of(north));
        when(stock.findForUpdate(1L, 1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.issue(request(1), null)).isInstanceOf(InsufficientStockException.class)
                .hasMessageContaining("No stock");
    }

    @Test
    void transferMovesUnitsInBothLockOrders() {
        StockItem atNorth = new StockItem(mouse, north, 10);
        StockItem atSouth = new StockItem(mouse, south, 0);
        when(products.findById(1L)).thenReturn(Optional.of(mouse));
        when(warehouses.findById(1L)).thenReturn(Optional.of(north));
        when(warehouses.findById(2L)).thenReturn(Optional.of(south));
        when(warehouses.findWithLockById(1L)).thenReturn(Optional.of(north));
        when(warehouses.findWithLockById(2L)).thenReturn(Optional.of(south));
        when(stock.findForUpdate(1L, 1L)).thenReturn(Optional.of(atNorth));
        when(stock.findForUpdate(1L, 2L)).thenReturn(Optional.of(atSouth));
        movementsAreSaved();

        StockMovementResponse m = service.transfer(new StockTransferRequest(1L, 1L, 2L, 4, null, null), "bob");
        assertThat(m.type()).isEqualTo(MovementType.TRANSFER);
        assertThat(atNorth.getQuantity()).isEqualTo(6);
        assertThat(atSouth.getQuantity()).isEqualTo(4);

        service.transfer(new StockTransferRequest(1L, 2L, 1L, 4, null, null), null);
        assertThat(atNorth.getQuantity()).isEqualTo(10);
        assertThat(atSouth.getQuantity()).isZero();
    }

    @Test
    void transferWithoutSourceStockFails() {
        when(products.findById(1L)).thenReturn(Optional.of(mouse));
        when(warehouses.findById(2L)).thenReturn(Optional.of(south));
        when(warehouses.findWithLockById(1L)).thenReturn(Optional.of(north));
        when(stock.findForUpdate(1L, 2L)).thenReturn(Optional.empty());
        when(stock.findForUpdate(1L, 1L)).thenReturn(Optional.of(new StockItem(mouse, north, 0)));

        assertThatThrownBy(() -> service.transfer(new StockTransferRequest(1L, 2L, 1L, 1, null, null), null))
                .isInstanceOf(InsufficientStockException.class).hasMessageContaining("WH-SOUTH");
    }

    @Test
    void adjustRequiresAMatchingIfMatchAndRecordsTheSignedDifference() {
        StockItem item = withId(new StockItem(mouse, north, 10), 7);
        item.setVersion(3L);
        StockAdjustmentRequest count = new StockAdjustmentRequest(8, "Annual count");

        assertThatThrownBy(() -> service.adjust(7L, count, null, null))
                .isInstanceOf(PreconditionRequiredException.class);

        when(stock.findWithDetailsById(7L)).thenReturn(Optional.of(item));
        assertThatThrownBy(() -> service.adjust(7L, count, "\"2\"", null))
                .isInstanceOf(PreconditionFailedException.class);

        movementsAreSaved();
        StockItemResponse result = service.adjust(7L, count, "\"3\"", "carol");

        assertThat(result.quantity()).isEqualTo(8);
        ArgumentCaptor<StockMovement> movement = ArgumentCaptor.forClass(StockMovement.class);
        verify(movements).save(movement.capture());
        assertThat(movement.getValue().getType()).isEqualTo(MovementType.ADJUSTMENT);
        assertThat(movement.getValue().getQuantity()).isEqualTo(-2);
        assertThat(movement.getValue().getFromWarehouse()).isSameAs(north);
        assertThat(movement.getValue().getNote()).isEqualTo("Annual count");
    }

    @Test
    void adjustUnknownItemIsNotFound() {
        when(stock.findWithDetailsById(7L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.adjust(7L, new StockAdjustmentRequest(1, "x"), "\"0\"", null))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void purgeRejectsFutureCutoff() {
        assertThatThrownBy(() -> service.purgeMovements(Instant.now().plusSeconds(3600)))
                .isInstanceOf(ConflictException.class);

        when(movements.purgeOlderThan(any())).thenReturn(3);
        assertThat(service.purgeMovements(Instant.parse("2020-01-01T00:00:00Z"))).isEqualTo(3);
    }
}
