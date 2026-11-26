INSERT INTO warehouses (id, name) VALUES (1, 'Northside Fulfillment Center');
INSERT INTO products (sku, name) VALUES ('BR-CLASP-01', 'Classic clasp bracelet');

INSERT INTO supplier_batches (id, warehouse_id, sku, supplier_name, batch_code, received_quantity, available_quantity, recalled)
VALUES
    (1, 1, 'BR-CLASP-01', 'Harbor Metals', 'BATCH-A-2401', 10, 8, FALSE),
    (2, 1, 'BR-CLASP-01', 'Harbor Metals', 'BATCH-B-2402', 10, 9, FALSE);

INSERT INTO customer_orders (id, order_number, warehouse_id, batch_id, quantity, fulfillment_status, recall_classification)
VALUES
    (1, 'BT-1001', 1, 1, 1, 'SHIPPED', 'CLEAR'),
    (2, 'BT-1002', 1, 1, 1, 'PACKED', 'CLEAR'),
    (3, 'BT-1003', 1, 2, 1, 'PACKED', 'CLEAR');

INSERT INTO dispatch_events (id, order_id, dispatched_at)
VALUES (1, 1, CURRENT_TIMESTAMP - INTERVAL '2 hours');

ALTER TABLE warehouses ALTER COLUMN id RESTART WITH 2;
ALTER TABLE supplier_batches ALTER COLUMN id RESTART WITH 3;
ALTER TABLE customer_orders ALTER COLUMN id RESTART WITH 4;
ALTER TABLE dispatch_events ALTER COLUMN id RESTART WITH 2;
