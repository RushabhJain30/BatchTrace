package com.batchtrace.service;

import com.batchtrace.api.ApiException;
import com.batchtrace.api.OrderView;
import com.batchtrace.api.RecallRequest;
import com.batchtrace.api.RecallView;
import com.batchtrace.domain.BatchOperation;
import com.batchtrace.domain.BatchOperationObserver;
import com.batchtrace.domain.CustomerOrder;
import com.batchtrace.domain.FulfillmentStatus;
import com.batchtrace.domain.Recall;
import com.batchtrace.domain.RecallClassification;
import com.batchtrace.domain.SupplierBatch;
import com.batchtrace.repository.CustomerOrderRepository;
import com.batchtrace.repository.DispatchEventRepository;
import com.batchtrace.repository.RecallRepository;
import com.batchtrace.repository.SupplierBatchRepository;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RecallService {
    private final SupplierBatchRepository batches;
    private final CustomerOrderRepository orders;
    private final RecallRepository recalls;
    private final DispatchEventRepository dispatchEvents;
    private final BatchOperationObserver operationObserver;

    public RecallService(
            SupplierBatchRepository batches,
            CustomerOrderRepository orders,
            RecallRepository recalls,
            DispatchEventRepository dispatchEvents,
            BatchOperationObserver operationObserver) {
        this.batches = batches;
        this.orders = orders;
        this.recalls = recalls;
        this.dispatchEvents = dispatchEvents;
        this.operationObserver = operationObserver;
    }

    @Transactional
    public RecallView activate(RecallRequest request) {
        SupplierBatch initialBatch = batches.findByBatchCode(request.batchCode())
                .orElseThrow(() -> ApiException.notFound("Supplier batch " + request.batchCode() + " was not found."));
        operationObserver.beforeBatchLock(BatchOperation.RECALL);
        SupplierBatch batch = batches.findByIdForUpdate(initialBatch.getId())
                .orElseThrow(() -> ApiException.notFound("Supplier batch " + request.batchCode() + " was not found."));
        operationObserver.afterBatchLock(BatchOperation.RECALL);

        Recall recall = recalls.findByBatch_Id(batch.getId()).orElse(null);
        if (recall == null) {
            batch.activateRecall();
            recall = recalls.save(new Recall(batch, request.reason().trim()));
            for (CustomerOrder order : orders.findByBatch_IdOrderByIdAsc(batch.getId())) {
                RecallClassification classification = order.getFulfillmentStatus() == FulfillmentStatus.SHIPPED
                        ? RecallClassification.FOLLOW_UP
                        : RecallClassification.STOP_DISPATCH;
                order.classify(classification);
            }
        }
        return toRecallView(recall);
    }

    @Transactional(readOnly = true)
    public RecallView getRecall(Long recallId) {
        Recall recall = recalls.findById(recallId)
                .orElseThrow(() -> ApiException.notFound("Recall " + recallId + " was not found."));
        return toRecallView(recall);
    }

    @Transactional(readOnly = true)
    public RecallView getRecallForBatch(String batchCode) {
        SupplierBatch batch = batches.findByBatchCode(batchCode)
                .orElseThrow(() -> ApiException.notFound("Supplier batch " + batchCode + " was not found."));
        Recall recall = recalls.findByBatch_Id(batch.getId())
                .orElseThrow(() -> ApiException.notFound("No recall is active for batch " + batchCode + "."));
        return toRecallView(recall);
    }

    private RecallView toRecallView(Recall recall) {
        SupplierBatch batch = recall.getBatch();
        List<CustomerOrder> batchOrders = orders.findByBatch_IdOrderByIdAsc(batch.getId());
        List<OrderView> followUp = batchOrders.stream()
                .filter(order -> order.getRecallClassification() == RecallClassification.FOLLOW_UP)
                .map(this::toOrderView)
                .toList();
        List<OrderView> stopped = batchOrders.stream()
                .filter(order -> order.getRecallClassification() == RecallClassification.STOP_DISPATCH)
                .map(this::toOrderView)
                .toList();
        return new RecallView(
                recall.getId(),
                batch.getBatchCode(),
                batch.getSupplierName(),
                batch.getProduct().getSku(),
                recall.getReason(),
                recall.getCreatedAt(),
                recall.getActivatedAt(),
                followUp,
                stopped);
    }

    private OrderView toOrderView(CustomerOrder order) {
        return OrderView.from(
                order,
                dispatchEvents.findByOrder_Id(order.getId())
                        .map(event -> event.getDispatchedAt())
                        .orElse(null));
    }
}
