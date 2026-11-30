package com.batchtrace.service;

import com.batchtrace.api.ApiException;
import com.batchtrace.api.AssignOrderRequest;
import com.batchtrace.api.BatchView;
import com.batchtrace.api.DashboardView;
import com.batchtrace.api.DispatchResponse;
import com.batchtrace.api.OrderView;
import com.batchtrace.api.ReceiptRequest;
import com.batchtrace.domain.BatchOperation;
import com.batchtrace.domain.BatchOperationObserver;
import com.batchtrace.domain.CustomerOrder;
import com.batchtrace.domain.DispatchEvent;
import com.batchtrace.domain.FulfillmentStatus;
import com.batchtrace.domain.Product;
import com.batchtrace.domain.RecallClassification;
import com.batchtrace.domain.SupplierBatch;
import com.batchtrace.domain.Warehouse;
import com.batchtrace.repository.CustomerOrderRepository;
import com.batchtrace.repository.DispatchEventRepository;
import com.batchtrace.repository.ProductRepository;
import com.batchtrace.repository.SupplierBatchRepository;
import com.batchtrace.repository.WarehouseRepository;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WarehouseService {
    private final WarehouseRepository warehouses;
    private final ProductRepository products;
    private final SupplierBatchRepository batches;
    private final CustomerOrderRepository orders;
    private final DispatchEventRepository dispatchEvents;
    private final BatchOperationObserver operationObserver;

    public WarehouseService(
            WarehouseRepository warehouses,
            ProductRepository products,
            SupplierBatchRepository batches,
            CustomerOrderRepository orders,
            DispatchEventRepository dispatchEvents,
            BatchOperationObserver operationObserver) {
        this.warehouses = warehouses;
        this.products = products;
        this.batches = batches;
        this.orders = orders;
        this.dispatchEvents = dispatchEvents;
        this.operationObserver = operationObserver;
    }

    @Transactional(readOnly = true)
    public DashboardView dashboard() {
        List<BatchView> batchViews = batches.findAllByOrderByIdAsc().stream()
                .map(BatchView::from)
                .toList();
        List<OrderView> orderViews = orderViews();
        String warehouseName = warehouses.findAll().stream()
                .findFirst()
                .map(Warehouse::getName)
                .orElse("Warehouse");
        return new DashboardView(warehouseName, batchViews, orderViews);
    }

    @Transactional(readOnly = true)
    public List<BatchView> listBatches() {
        return batches.findAllByOrderByIdAsc().stream().map(BatchView::from).toList();
    }

    @Transactional(readOnly = true)
    public List<OrderView> listOrders() {
        return orderViews();
    }

    @Transactional
    public BatchView receiveStock(ReceiptRequest request) {
        Warehouse warehouse = warehouses.findById(request.warehouseId())
                .orElseThrow(() -> ApiException.notFound("Warehouse " + request.warehouseId() + " was not found."));
        Product product = products.findById(request.sku())
                .orElseThrow(() -> ApiException.notFound("SKU " + request.sku() + " was not found."));

        Optional<SupplierBatch> existing = batches.findByBatchCode(request.batchCode());
        if (existing.isEmpty()) {
            SupplierBatch created = new SupplierBatch(
                    warehouse, product, request.supplierName(), request.batchCode(), request.quantity());
            return BatchView.from(batches.save(created));
        }

        // The batch already exists: lock it so a concurrent recall or dispatch sees a consistent quantity.
        SupplierBatch batch = lockBatch(existing.get().getId(), BatchOperation.INVENTORY);
        boolean sameDetails = batch.getWarehouse().getId().equals(warehouse.getId())
                && batch.getProduct().getSku().equals(product.getSku())
                && batch.getSupplierName().equals(request.supplierName());
        if (!sameDetails) {
            throw ApiException.conflict("BATCH_DETAILS_MISMATCH",
                    "That batch code is already registered with different supplier, SKU, or warehouse details.");
        }
        if (batch.isRecalled()) {
            throw ApiException.conflict("BATCH_RECALLED",
                    "Stock cannot be received into recalled batch " + batch.getBatchCode() + ".");
        }
        batch.receive(request.quantity());
        return BatchView.from(batch);
    }

    @Transactional
    public OrderView assignOrder(AssignOrderRequest request) {
        Warehouse warehouse = warehouses.findById(request.warehouseId())
                .orElseThrow(() -> ApiException.notFound("Warehouse " + request.warehouseId() + " was not found."));
        Product product = products.findById(request.sku())
                .orElseThrow(() -> ApiException.notFound("SKU " + request.sku() + " was not found."));
        SupplierBatch initialBatch = batches.findByBatchCode(request.batchCode())
                .orElseThrow(() -> ApiException.notFound("Supplier batch " + request.batchCode() + " was not found."));
        SupplierBatch batch = lockBatch(initialBatch.getId(), BatchOperation.ASSIGNMENT);

        if (!batch.getWarehouse().getId().equals(warehouse.getId()) || !batch.getProduct().getSku().equals(product.getSku())) {
            throw ApiException.conflict("BATCH_ASSIGNMENT_MISMATCH", "The selected batch does not belong to this warehouse and SKU.");
        }
        if (orders.findByOrderNumber(request.orderNumber()).isPresent()) {
            throw ApiException.conflict("ORDER_ALREADY_EXISTS", "Order " + request.orderNumber() + " already exists.");
        }
        if (batch.isRecalled()) {
            throw ApiException.conflict("BATCH_RECALLED", "Stock from " + batch.getBatchCode() + " cannot be assigned because it is recalled.");
        }
        if (batch.getAvailableQuantity() < request.quantity()) {
            throw ApiException.conflict("INSUFFICIENT_STOCK", "Only " + batch.getAvailableQuantity() + " units are available in " + batch.getBatchCode() + ".");
        }

        batch.allocate(request.quantity());
        CustomerOrder order = orders.save(new CustomerOrder(
                request.orderNumber(), warehouse, batch, request.quantity()));
        return OrderView.from(order, null);
    }

    @Transactional
    public DispatchResponse confirmDispatch(Long orderId) {
        CustomerOrder initialOrder = orders.findById(orderId)
                .orElseThrow(() -> ApiException.notFound("Order " + orderId + " was not found."));

        operationObserver.beforeBatchLock(BatchOperation.DISPATCH);
        SupplierBatch batch = batches.findByIdForUpdate(initialOrder.getBatch().getId())
                .orElseThrow(() -> ApiException.notFound("Supplier batch for order " + orderId + " was not found."));
        operationObserver.afterBatchLock(BatchOperation.DISPATCH);

        CustomerOrder order = orders.findByIdForUpdate(orderId)
                .orElseThrow(() -> ApiException.notFound("Order " + orderId + " was not found."));
        if (order.getFulfillmentStatus() == FulfillmentStatus.SHIPPED) {
            return new DispatchResponse(toOrderView(order), true, "This order was already dispatched.");
        }
        if (batch.isRecalled() || order.getRecallClassification() == RecallClassification.STOP_DISPATCH) {
            throw ApiException.conflict("RECALL_BLOCKS_DISPATCH", "Dispatch blocked: batch " + batch.getBatchCode() + " is under recall.");
        }

        order.markShipped();
        DispatchEvent event = dispatchEvents.save(new DispatchEvent(order));
        return new DispatchResponse(OrderView.from(order, event.getDispatchedAt()), false, "Dispatch confirmed.");
    }

    @Transactional(readOnly = true)
    public OrderView getOrder(Long orderId) {
        CustomerOrder order = orders.findById(orderId)
                .orElseThrow(() -> ApiException.notFound("Order " + orderId + " was not found."));
        return toOrderView(order);
    }

    private SupplierBatch lockBatch(Long batchId, BatchOperation operation) {
        operationObserver.beforeBatchLock(operation);
        SupplierBatch batch = batches.findByIdForUpdate(batchId)
                .orElseThrow(() -> ApiException.notFound("Supplier batch " + batchId + " was not found."));
        operationObserver.afterBatchLock(operation);
        return batch;
    }

    /** Loads all orders and their dispatch times with two queries instead of one per order. */
    private List<OrderView> orderViews() {
        List<CustomerOrder> all = orders.findAllByOrderByIdAsc();
        List<Long> ids = all.stream().map(CustomerOrder::getId).toList();
        Map<Long, Instant> dispatchedAt = dispatchEvents.findByOrder_IdIn(ids).stream()
                .collect(Collectors.toMap(e -> e.getOrder().getId(), DispatchEvent::getDispatchedAt));
        return all.stream()
                .map(order -> OrderView.from(order, dispatchedAt.get(order.getId())))
                .toList();
    }

    private OrderView toOrderView(CustomerOrder order) {
        Instant dispatchedAt = dispatchEvents.findByOrder_Id(order.getId())
                .map(DispatchEvent::getDispatchedAt)
                .orElse(null);
        return OrderView.from(order, dispatchedAt);
    }
}
