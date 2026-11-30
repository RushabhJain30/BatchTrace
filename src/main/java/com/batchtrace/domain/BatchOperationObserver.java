package com.batchtrace.domain;

/**
 * A test seam around the supplier-batch row lock.
 *
 * <p>The recall/dispatch race can only be tested reliably if a test can pause one operation
 * right after it takes the lock and then start the competing operation. The service calls these
 * methods immediately before and after acquiring the lock. In production the no-op
 * implementation does nothing; {@code RecallDispatchConcurrencyTest} replaces it with latches
 * so the outcome never depends on {@code Thread.sleep}.
 */
public interface BatchOperationObserver {
    default void beforeBatchLock(BatchOperation operation) {
    }

    default void afterBatchLock(BatchOperation operation) {
    }
}
