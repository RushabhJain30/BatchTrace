package com.batchtrace.api;

public record DispatchResponse(OrderView order, boolean alreadyDispatched, String message) {
}
