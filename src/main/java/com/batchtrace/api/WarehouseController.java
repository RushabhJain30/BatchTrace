package com.batchtrace.api;

import com.batchtrace.service.WarehouseService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class WarehouseController {
    private final WarehouseService warehouseService;

    public WarehouseController(WarehouseService warehouseService) {
        this.warehouseService = warehouseService;
    }

    @GetMapping("/dashboard")
    public DashboardView dashboard() {
        return warehouseService.dashboard();
    }

    @GetMapping("/batches")
    public List<BatchView> batches() {
        return warehouseService.listBatches();
    }

    @PostMapping("/batches/receipts")
    @ResponseStatus(HttpStatus.CREATED)
    public BatchView receiveStock(@Valid @RequestBody ReceiptRequest request) {
        return warehouseService.receiveStock(request);
    }

    @GetMapping("/orders")
    public List<OrderView> orders() {
        return warehouseService.listOrders();
    }

    @PostMapping("/orders")
    @ResponseStatus(HttpStatus.CREATED)
    public OrderView assignOrder(@Valid @RequestBody AssignOrderRequest request) {
        return warehouseService.assignOrder(request);
    }

    @PostMapping("/orders/{orderId}/dispatch")
    public DispatchResponse dispatch(@PathVariable Long orderId) {
        return warehouseService.confirmDispatch(orderId);
    }
}
