package com.batchtrace.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.batchtrace.api.ApiException;
import com.batchtrace.api.DispatchResponse;
import com.batchtrace.domain.CustomerOrder;
import com.batchtrace.domain.DispatchEvent;
import com.batchtrace.domain.FulfillmentStatus;
import com.batchtrace.domain.NoOpBatchOperationObserver;
import com.batchtrace.domain.Product;
import com.batchtrace.domain.SupplierBatch;
import com.batchtrace.domain.Warehouse;
import com.batchtrace.repository.CustomerOrderRepository;
import com.batchtrace.repository.DispatchEventRepository;
import com.batchtrace.repository.ProductRepository;
import com.batchtrace.repository.SupplierBatchRepository;
import com.batchtrace.repository.WarehouseRepository;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Fast tests for the dispatch rules. They use mocked repositories, so they run without Docker.
 * The PostgreSQL lock behaviour itself is covered by RecallDispatchConcurrencyTest.
 */
class WarehouseServiceDispatchTest {
    private static final long ORDER_ID = 1L;

    private final SupplierBatchRepository batches = mock(SupplierBatchRepository.class);
    private final CustomerOrderRepository orders = mock(CustomerOrderRepository.class);
    private final DispatchEventRepository dispatchEvents = mock(DispatchEventRepository.class);
    private WarehouseService service;
    private SupplierBatch batch;
    private CustomerOrder order;

    @BeforeEach
    void setUp() {
        service = new WarehouseService(
                mock(WarehouseRepository.class),
                mock(ProductRepository.class),
                batches,
                orders,
                dispatchEvents,
                new NoOpBatchOperationObserver());

        Warehouse warehouse = mock(Warehouse.class);
        Product product = mock(Product.class);
        batch = new SupplierBatch(warehouse, product, "Supplier", "BATCH-1", 10);
        order = new CustomerOrder("ORD-1", warehouse, batch, 2);

        when(orders.findById(ORDER_ID)).thenReturn(Optional.of(order));
        when(orders.findByIdForUpdate(ORDER_ID)).thenReturn(Optional.of(order));
        when(batches.findByIdForUpdate(any())).thenReturn(Optional.of(batch));
        when(dispatchEvents.save(any(DispatchEvent.class))).thenAnswer(call -> call.getArgument(0));
    }

    @Test
    void clearOrderShipsAndRecordsOneEvent() {
        DispatchResponse response = service.confirmDispatch(ORDER_ID);

        assertThat(response.alreadyDispatched()).isFalse();
        assertThat(order.getFulfillmentStatus()).isEqualTo(FulfillmentStatus.SHIPPED);
        verify(dispatchEvents).save(any(DispatchEvent.class));
    }

    @Test
    void recalledBatchBlocksDispatch() {
        batch.activateRecall();

        assertThatThrownBy(() -> service.confirmDispatch(ORDER_ID))
                .isInstanceOf(ApiException.class)
                .extracting(error -> ((ApiException) error).getCode())
                .isEqualTo("RECALL_BLOCKS_DISPATCH");

        assertThat(order.getFulfillmentStatus()).isEqualTo(FulfillmentStatus.PACKED);
        verify(dispatchEvents, never()).save(any(DispatchEvent.class));
    }

    @Test
    void dispatchingTwiceDoesNotCreateASecondEvent() {
        order.markShipped();

        DispatchResponse response = service.confirmDispatch(ORDER_ID);

        assertThat(response.alreadyDispatched()).isTrue();
        verify(dispatchEvents, never()).save(any(DispatchEvent.class));
    }

    @Test
    void unknownOrderIsNotFound() {
        when(orders.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.confirmDispatch(99L))
                .isInstanceOf(ApiException.class)
                .extracting(error -> ((ApiException) error).getStatus().value())
                .isEqualTo(404);
    }
}
