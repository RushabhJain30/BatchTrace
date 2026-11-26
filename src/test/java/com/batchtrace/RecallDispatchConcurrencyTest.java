package com.batchtrace;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.batchtrace.api.ApiException;
import com.batchtrace.api.RecallRequest;
import com.batchtrace.domain.BatchOperation;
import com.batchtrace.domain.BatchOperationObserver;
import com.batchtrace.service.RecallService;
import com.batchtrace.service.WarehouseService;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@Testcontainers(disabledWithoutDocker = true)
@Import(RecallDispatchConcurrencyTest.HookConfiguration.class)
class RecallDispatchConcurrencyTest {
    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("batchtrace")
            .withUsername("batchtrace")
            .withPassword("batchtrace");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private WarehouseService warehouseService;

    @Autowired
    private RecallService recallService;

    @Autowired
    private CoordinatedObserver observer;

    @BeforeEach
    void resetSeededScenario() {
        jdbc.update("DELETE FROM recalls");
        jdbc.update("DELETE FROM dispatch_events");
        jdbc.update("""
                UPDATE customer_orders
                SET fulfillment_status = CASE WHEN id = 1 THEN 'SHIPPED' ELSE 'PACKED' END,
                    recall_classification = 'CLEAR'
                """);
        jdbc.update("UPDATE supplier_batches SET recalled = FALSE, available_quantity = CASE WHEN id = 1 THEN 8 ELSE 9 END");
        jdbc.update("INSERT INTO dispatch_events (order_id, dispatched_at) VALUES (1, CURRENT_TIMESTAMP - INTERVAL '2 hours')");
        observer.disarm();
    }

    @Test
    void seededRecallSeparatesFollowUpFromBlockedOrdersAndDuplicateRequestsAreIdempotent() {
        var firstRecall = recallService.activate(new RecallRequest("BATCH-A-2401", "Supplier reported faulty clasps."));

        assertThat(firstRecall.followUpOrders()).extracting("orderNumber").containsExactly("BT-1001");
        assertThat(firstRecall.stoppedOrders()).extracting("orderNumber").containsExactly("BT-1002");

        var repeatedRecall = recallService.activate(new RecallRequest("BATCH-A-2401", "A later duplicate request."));
        assertThat(repeatedRecall.id()).isEqualTo(firstRecall.id());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM recalls", Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT fulfillment_status FROM customer_orders WHERE id = 1", String.class))
                .isEqualTo("SHIPPED");
        assertThat(jdbc.queryForObject("SELECT batch_id FROM customer_orders WHERE id = 1", Long.class)).isEqualTo(1L);

        assertThatThrownBy(() -> warehouseService.confirmDispatch(2L))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("Dispatch blocked");
        var eligibleDispatch = warehouseService.confirmDispatch(3L);
        assertThat(eligibleDispatch.alreadyDispatched()).isFalse();
        assertThat(eligibleDispatch.order().fulfillmentStatus()).hasToString("SHIPPED");

        var duplicateDispatch = warehouseService.confirmDispatch(3L);
        assertThat(duplicateDispatch.alreadyDispatched()).isTrue();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM dispatch_events WHERE order_id = 3", Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM dispatch_events", Integer.class)).isEqualTo(2);
    }

    @Test
    void recallLockWinningMeansDispatchWaitsAndThenIsRejected() throws Exception {
        observer.arm(BatchOperation.RECALL, BatchOperation.DISPATCH);
        ExecutorService workers = Executors.newFixedThreadPool(2);
        try {
            Future<?> recall = workers.submit(() ->
                    recallService.activate(new RecallRequest("BATCH-A-2401", "Faulty clasps")));
            observer.awaitFirstLock();
            Future<?> dispatch = workers.submit(() -> warehouseService.confirmDispatch(2L));
            observer.awaitSecondOperation();
            observer.releaseFirst();

            recall.get(10, TimeUnit.SECONDS);
            ExecutionException failure = assertThrows(ExecutionException.class, () -> dispatch.get(10, TimeUnit.SECONDS));
            assertThat(failure.getCause()).isInstanceOf(ApiException.class)
                    .hasMessageContaining("Dispatch blocked");
            assertThat(jdbc.queryForObject(
                    "SELECT recall_classification FROM customer_orders WHERE id = 2", String.class))
                    .isEqualTo("STOP_DISPATCH");
            assertThat(jdbc.queryForObject(
                    "SELECT COUNT(*) FROM dispatch_events WHERE order_id = 2", Integer.class))
                    .isZero();
        } finally {
            observer.releaseFirst();
            workers.shutdownNow();
        }
    }

    @Test
    void dispatchLockWinningMeansShippedOrderAppearsOnRecallFollowUpList() throws Exception {
        observer.arm(BatchOperation.DISPATCH, BatchOperation.RECALL);
        ExecutorService workers = Executors.newFixedThreadPool(2);
        try {
            Future<?> dispatch = workers.submit(() -> warehouseService.confirmDispatch(2L));
            observer.awaitFirstLock();
            Future<?> recall = workers.submit(() ->
                    recallService.activate(new RecallRequest("BATCH-A-2401", "Faulty clasps")));
            observer.awaitSecondOperation();
            observer.releaseFirst();

            dispatch.get(10, TimeUnit.SECONDS);
            Object recallResult = recall.get(10, TimeUnit.SECONDS);
            assertThat(recallResult).isNotNull();
            assertThat(jdbc.queryForObject(
                    "SELECT recall_classification FROM customer_orders WHERE id = 2", String.class))
                    .isEqualTo("FOLLOW_UP");
            assertThat(jdbc.queryForObject(
                    "SELECT COUNT(*) FROM dispatch_events WHERE order_id = 2", Integer.class))
                    .isEqualTo(1);
        } finally {
            observer.releaseFirst();
            workers.shutdownNow();
        }
    }

    @TestConfiguration
    static class HookConfiguration {
        @Bean
        @Primary
        CoordinatedObserver coordinatedObserver() {
            return new CoordinatedObserver();
        }
    }

    static class CoordinatedObserver implements BatchOperationObserver {
        private volatile BatchOperation pausedOperation;
        private volatile BatchOperation secondOperation;
        private volatile CountDownLatch firstLockAcquired = new CountDownLatch(0);
        private volatile CountDownLatch secondAtLock = new CountDownLatch(0);
        private volatile CountDownLatch allowFirstToContinue = new CountDownLatch(0);

        void arm(BatchOperation pausedOperation, BatchOperation secondOperation) {
            this.pausedOperation = pausedOperation;
            this.secondOperation = secondOperation;
            firstLockAcquired = new CountDownLatch(1);
            secondAtLock = new CountDownLatch(1);
            allowFirstToContinue = new CountDownLatch(1);
        }

        void disarm() {
            pausedOperation = null;
            secondOperation = null;
            releaseFirst();
        }

        void awaitFirstLock() throws InterruptedException {
            assertThat(firstLockAcquired.await(10, TimeUnit.SECONDS)).isTrue();
        }

        void awaitSecondOperation() throws InterruptedException {
            assertThat(secondAtLock.await(10, TimeUnit.SECONDS)).isTrue();
        }

        void releaseFirst() {
            allowFirstToContinue.countDown();
        }

        @Override
        public void beforeBatchLock(BatchOperation operation) {
            if (operation == secondOperation) {
                secondAtLock.countDown();
            }
        }

        @Override
        public void afterBatchLock(BatchOperation operation) {
            if (operation == pausedOperation) {
                firstLockAcquired.countDown();
                try {
                    if (!allowFirstToContinue.await(10, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("Timed out waiting to release the first batch operation.");
                    }
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException("Interrupted while coordinating the batch operation.", exception);
                }
            }
        }
    }
}
