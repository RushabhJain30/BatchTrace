package com.batchtrace.api;

import java.util.List;

public record DashboardView(String warehouseName, List<BatchView> batches, List<OrderView> orders) {
}
