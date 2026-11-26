import { FormEvent, useCallback, useEffect, useState } from "react";
import { api } from "./api";
import type { Batch, Dashboard, Order, Recall } from "./types";

const initialDashboard: Dashboard = { warehouseName: "Warehouse", batches: [], orders: [] };
const recallReason = "Supplier reported faulty clasps.";

function App() {
  const [dashboard, setDashboard] = useState(initialDashboard);
  const [recall, setRecall] = useState<Recall | null>(null);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState<string | null>(null);
  const [notice, setNotice] = useState<{ text: string; tone: "success" | "error" } | null>(null);

  const refresh = useCallback(async () => {
    setLoading(true);
    try {
      const data = await api.dashboard();
      setDashboard(data);
      const recalledBatch = data.batches.find((batch) => batch.recalled);
      if (recalledBatch) {
        setRecall(await api.recallForBatch(recalledBatch.batchCode));
      } else {
        setRecall(null);
      }
    } catch (error) {
      setNotice({ text: messageFor(error), tone: "error" });
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    void refresh();
  }, [refresh]);

  async function openRecall(batch: Batch) {
    setBusy(`recall-${batch.id}`);
    setNotice(null);
    try {
      const opened = await api.activateRecall(batch.batchCode, recallReason);
      setRecall(opened);
      setNotice({ text: `Recall opened for ${batch.batchCode}.`, tone: "success" });
      await refresh();
    } catch (error) {
      setNotice({ text: messageFor(error), tone: "error" });
    } finally {
      setBusy(null);
    }
  }

  async function viewRecall(batch: Batch) {
    setBusy(`recall-${batch.id}`);
    try {
      setRecall(await api.recallForBatch(batch.batchCode));
    } catch (error) {
      setNotice({ text: messageFor(error), tone: "error" });
    } finally {
      setBusy(null);
    }
  }

  async function tryDispatch(order: Order) {
    setBusy(`dispatch-${order.id}`);
    setNotice(null);
    try {
      const result = await api.dispatch(order.id);
      setNotice({
        text: result.alreadyDispatched
          ? `${order.orderNumber} was already dispatched; no duplicate event was created.`
          : `${order.orderNumber} is cleared for dispatch.`,
        tone: "success",
      });
      await refresh();
    } catch (error) {
      setNotice({ text: messageFor(error), tone: "error" });
    } finally {
      setBusy(null);
    }
  }

  async function receiveStock(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const formElement = event.currentTarget;
    const form = new FormData(formElement);
    setBusy("receive");
    setNotice(null);
    try {
      await api.receiveStock({
        warehouseId: 1,
        sku: String(form.get("sku")),
        supplierName: String(form.get("supplierName")),
        batchCode: String(form.get("batchCode")),
        quantity: Number(form.get("quantity")),
      });
      formElement.reset();
      setNotice({ text: "Stock receipt recorded.", tone: "success" });
      await refresh();
    } catch (error) {
      setNotice({ text: messageFor(error), tone: "error" });
    } finally {
      setBusy(null);
    }
  }

  async function assignOrder(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const formElement = event.currentTarget;
    const form = new FormData(formElement);
    setBusy("assign");
    setNotice(null);
    try {
      await api.assignOrder({
        orderNumber: String(form.get("orderNumber")),
        warehouseId: 1,
        sku: String(form.get("sku")),
        batchCode: String(form.get("batchCode")),
        quantity: Number(form.get("quantity")),
      });
      formElement.reset();
      setNotice({ text: "Order packed and assigned to its supplier batch.", tone: "success" });
      await refresh();
    } catch (error) {
      setNotice({ text: messageFor(error), tone: "error" });
    } finally {
      setBusy(null);
    }
  }

  const shippedCount = dashboard.orders.filter((order) => order.fulfillmentStatus === "SHIPPED").length;
  const packedCount = dashboard.orders.filter((order) => order.fulfillmentStatus === "PACKED").length;
  const stoppedCount = dashboard.orders.filter((order) => order.recallClassification === "STOP_DISPATCH").length;

  return (
    <main className="shell">
      <header className="topbar">
        <a className="brand" href="/" aria-label="BatchTrace home">
          <span className="brand-mark">B</span>
          <span>BatchTrace</span>
        </a>
        <div className="topbar-right">
          <span className="location"><span className="location-dot" />{dashboard.warehouseName}</span>
          <button className="button button-quiet" onClick={() => void refresh()} disabled={loading}>
            {loading ? "Refreshing…" : "Refresh"}
          </button>
        </div>
      </header>

      <section className="page-heading">
        <div>
          <p className="eyebrow">WAREHOUSE OPERATIONS / TRACEABILITY</p>
          <h1>Know what can leave.</h1>
          <p className="subtitle">Follow every bracelet from supplier batch to packed order.</p>
        </div>
        <div className="demo-label"><span className="demo-dot" /> LIVE DEMO DATA</div>
      </section>

      {notice && (
        <div className={`notice notice-${notice.tone}`} role="status">
          <span>{notice.tone === "success" ? "✓" : "!"}</span>
          <p>{notice.text}</p>
          <button aria-label="Dismiss message" onClick={() => setNotice(null)}>×</button>
        </div>
      )}

      <section className="metric-row" aria-label="Warehouse summary">
        <Metric label="Supplier batches" value={dashboard.batches.length} detail="tracked at this site" />
        <Metric label="Packed orders" value={packedCount} detail="awaiting dispatch" />
        <Metric label="Already shipped" value={shippedCount} detail="kept in the trace" />
        <Metric label="Dispatch holds" value={stoppedCount} detail="stopped by recall" warning={stoppedCount > 0} />
      </section>

      <section className="panel" aria-labelledby="batches-title">
        <div className="section-heading">
          <div>
            <p className="eyebrow">INVENTORY TRACE</p>
            <h2 id="batches-title">Supplier batches</h2>
          </div>
          <span className="count-pill">{dashboard.batches.length} batches</span>
        </div>
        <div className="table-scroll">
          <table>
            <thead>
              <tr><th>Batch</th><th>Supplier</th><th>Item</th><th>Received</th><th>Available</th><th>Batch status</th><th /></tr>
            </thead>
            <tbody>
              {dashboard.batches.map((batch) => (
                <tr key={batch.id}>
                  <td><span className="primary-cell">{batch.batchCode}</span><span className="secondary-cell">ID {batch.id}</span></td>
                  <td>{batch.supplierName}</td>
                  <td><span className="primary-cell">{batch.sku}</span><span className="secondary-cell">{batch.productName}</span></td>
                  <td>{batch.receivedQuantity} units</td>
                  <td><span className="stock-value">{batch.availableQuantity}</span><span className="secondary-inline"> units</span></td>
                  <td><StatusBadge tone={batch.recalled ? "danger" : "good"}>{batch.recalled ? "Recall active" : "Clear"}</StatusBadge></td>
                  <td className="action-cell">
                    {batch.recalled ? (
                      <button className="text-button" onClick={() => void viewRecall(batch)} disabled={busy === `recall-${batch.id}`}>View recall</button>
                    ) : (
                      <button className="text-button recall-action" onClick={() => void openRecall(batch)} disabled={busy === `recall-${batch.id}`}>
                        {busy === `recall-${batch.id}` ? "Opening…" : "Open recall"}
                      </button>
                    )}
                  </td>
                </tr>
              ))}
              {dashboard.batches.length === 0 && <EmptyRow colSpan={7} text="No supplier batches received yet." />}
            </tbody>
          </table>
        </div>
        <p className="panel-footnote"><span className="info-mark">i</span> Opening a recall stops packed orders from this batch. Shipped orders move to follow-up.</p>
      </section>

      <section className="panel orders-panel" aria-labelledby="orders-title">
        <div className="section-heading">
          <div>
            <p className="eyebrow">FULFILLMENT QUEUE</p>
            <h2 id="orders-title">Orders</h2>
          </div>
          <span className="count-pill">{dashboard.orders.length} orders</span>
        </div>
        <div className="table-scroll">
          <table>
            <thead>
              <tr><th>Order</th><th>Item</th><th>Supplier batch</th><th>Qty</th><th>Fulfillment</th><th>Recall classification</th><th>Dispatch</th></tr>
            </thead>
            <tbody>
              {dashboard.orders.map((order) => (
                <tr key={order.id}>
                  <td><span className="primary-cell">{order.orderNumber}</span><span className="secondary-cell">Order {order.id}</span></td>
                  <td>{order.sku}</td>
                  <td><span className={`batch-code ${order.recallClassification === "STOP_DISPATCH" || order.recallClassification === "FOLLOW_UP" ? "batch-code-alert" : ""}`}>{order.batchCode}</span></td>
                  <td>{order.quantity}</td>
                  <td><StatusBadge tone={order.fulfillmentStatus === "SHIPPED" ? "neutral" : "good"}>{order.fulfillmentStatus === "SHIPPED" ? "Shipped" : "Packed"}</StatusBadge></td>
                  <td><RecallBadge classification={order.recallClassification} /></td>
                  <td className="action-cell">
                    {order.fulfillmentStatus === "SHIPPED" ? (
                      <span className="already-shipped">Complete</span>
                    ) : (
                      <button
                        className={order.dispatchEligible ? "button button-small button-dark" : "button button-small button-outline-danger"}
                        onClick={() => void tryDispatch(order)}
                        disabled={busy === `dispatch-${order.id}`}
                        title={order.dispatchEligible ? "Confirm this packed order is dispatched" : "Try dispatch to see the recall conflict"}
                      >
                        {busy === `dispatch-${order.id}` ? "Checking…" : "Try dispatch"}
                      </button>
                    )}
                  </td>
                </tr>
              ))}
              {dashboard.orders.length === 0 && <EmptyRow colSpan={7} text="No customer orders have been assigned." />}
            </tbody>
          </table>
        </div>
        <p className="panel-footnote"><span className="info-mark">i</span> Dispatch is checked against the batch at the moment it is confirmed. A blocked attempt is safe to try.</p>
      </section>

      {recall && <RecallPanel recall={recall} />}

      <section className="tools-row" aria-label="Warehouse actions">
        <details className="tool-card">
          <summary><span className="tool-icon">＋</span><span><strong>Receive stock</strong><small>Record an incoming supplier batch</small></span><span className="summary-chevron">⌄</span></summary>
          <form className="compact-form" onSubmit={(event) => void receiveStock(event)}>
            <label>SKU<input name="sku" defaultValue="BR-CLASP-01" required /></label>
            <label>Supplier<input name="supplierName" defaultValue="Harbor Metals" required /></label>
            <label>Batch code<input name="batchCode" placeholder="BATCH-C-2403" required /></label>
            <label>Quantity<input name="quantity" type="number" min="1" defaultValue="10" required /></label>
            <button className="button button-dark" disabled={busy === "receive"}>{busy === "receive" ? "Saving…" : "Record receipt"}</button>
          </form>
        </details>
        <details className="tool-card">
          <summary><span className="tool-icon tool-icon-blue">↗</span><span><strong>Pack an order</strong><small>Assign available stock to an order</small></span><span className="summary-chevron">⌄</span></summary>
          <form className="compact-form" onSubmit={(event) => void assignOrder(event)}>
            <label>Order number<input name="orderNumber" placeholder="BT-1004" required /></label>
            <label>Batch<select name="batchCode" required defaultValue=""><option value="" disabled>Choose a batch</option>{dashboard.batches.map((batch) => <option key={batch.id} value={batch.batchCode} disabled={batch.recalled}>{batch.batchCode}{batch.recalled ? " · recalled" : ""}</option>)}</select></label>
            <label>SKU<input name="sku" defaultValue="BR-CLASP-01" required /></label>
            <label>Quantity<input name="quantity" type="number" min="1" defaultValue="1" required /></label>
            <button className="button button-dark" disabled={busy === "assign"}>{busy === "assign" ? "Saving…" : "Assign to order"}</button>
          </form>
        </details>
      </section>

      <footer className="footer">
        <span>BatchTrace <span className="footer-separator">·</span> Supplier-to-dispatch traceability</span>
        <span>Spring Boot <span className="footer-separator">/</span> PostgreSQL <span className="footer-separator">/</span> React</span>
      </footer>
    </main>
  );
}

function Metric({ label, value, detail, warning = false }: { label: string; value: number; detail: string; warning?: boolean }) {
  return (
    <article className={`metric-card ${warning ? "metric-warning" : ""}`}>
      <span className="metric-label">{label}</span>
      <strong className="metric-value">{value.toString().padStart(2, "0")}</strong>
      <span className="metric-detail">{detail}</span>
    </article>
  );
}

function StatusBadge({ children, tone }: { children: React.ReactNode; tone: "good" | "danger" | "neutral" }) {
  return <span className={`status-badge status-${tone}`}><span className="badge-dot" />{children}</span>;
}

function RecallBadge({ classification }: { classification: Order["recallClassification"] }) {
  if (classification === "FOLLOW_UP") return <StatusBadge tone="danger">Follow-up</StatusBadge>;
  if (classification === "STOP_DISPATCH") return <StatusBadge tone="danger">Stop dispatch</StatusBadge>;
  return <span className="plain-label">Clear</span>;
}

function RecallPanel({ recall }: { recall: Recall }) {
  return (
    <section className="recall-panel" aria-labelledby="recall-title">
      <div className="recall-panel-head">
        <div className="recall-emblem">!</div>
        <div className="recall-title-group">
          <p className="eyebrow">ACTIVE SUPPLIER RECALL</p>
          <h2 id="recall-title">{recall.batchCode}</h2>
          <p>{recall.reason}</p>
        </div>
        <div className="recall-meta"><span>Activated</span><strong>{new Date(recall.activatedAt).toLocaleString()}</strong></div>
      </div>
      <div className="impact-grid">
        <div className="impact-card impact-follow-up">
          <div className="impact-card-title"><span className="impact-symbol">↗</span><div><h3>Follow up</h3><p>Already shipped — customer action may be needed</p></div><b>{recall.followUpOrders.length}</b></div>
          {recall.followUpOrders.length ? (
            <ul>{recall.followUpOrders.map((order) => <li key={order.id}><strong>{order.orderNumber}</strong><span>Shipped from {order.batchCode}</span></li>)}</ul>
          ) : <p className="empty-impact">No shipped orders from this batch.</p>}
        </div>
        <div className="impact-card impact-stopped">
          <div className="impact-card-title"><span className="impact-symbol">Ⅱ</span><div><h3>Stopped before dispatch</h3><p>Packed orders that must stay in the warehouse</p></div><b>{recall.stoppedOrders.length}</b></div>
          {recall.stoppedOrders.length ? (
            <ul>{recall.stoppedOrders.map((order) => <li key={order.id}><strong>{order.orderNumber}</strong><span>Packed · {order.quantity} unit{order.quantity === 1 ? "" : "s"}</span></li>)}</ul>
          ) : <p className="empty-impact">No packed orders need to be stopped.</p>}
        </div>
      </div>
    </section>
  );
}

function EmptyRow({ colSpan, text }: { colSpan: number; text: string }) {
  return <tr><td className="empty-row" colSpan={colSpan}>{text}</td></tr>;
}

function messageFor(error: unknown) {
  return error instanceof Error ? error.message : "Something went wrong. Please try again.";
}

export default App;
