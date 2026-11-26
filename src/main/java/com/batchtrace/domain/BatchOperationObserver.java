package com.batchtrace.domain;

public interface BatchOperationObserver {
    default void beforeBatchLock(BatchOperation operation) {
    }

    default void afterBatchLock(BatchOperation operation) {
    }
}
