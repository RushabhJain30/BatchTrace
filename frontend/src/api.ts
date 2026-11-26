import type { ApiError, Dashboard, Order, Recall } from "./types";

async function request<T>(path: string, init?: RequestInit): Promise<T> {
  const response = await fetch(path, {
    ...init,
    headers: {
      "Content-Type": "application/json",
      ...init?.headers,
    },
  });
  if (!response.ok) {
    const problem = (await response.json().catch(() => null)) as ApiError | null;
    throw new Error(problem?.message ?? `Request failed (${response.status}).`);
  }
  return response.json() as Promise<T>;
}

export const api = {
  dashboard: () => request<Dashboard>("/api/dashboard"),
  activateRecall: (batchCode: string, reason: string) =>
    request<Recall>("/api/recalls", {
      method: "POST",
      body: JSON.stringify({ batchCode, reason }),
    }),
  recallForBatch: (batchCode: string) =>
    request<Recall>(`/api/recalls/batch/${encodeURIComponent(batchCode)}`),
  dispatch: (orderId: number) =>
    request<{ order: Order; alreadyDispatched: boolean; message: string }>(
      `/api/orders/${orderId}/dispatch`,
      { method: "POST" },
    ),
  receiveStock: (value: {
    warehouseId: number;
    sku: string;
    supplierName: string;
    batchCode: string;
    quantity: number;
  }) =>
    request("/api/batches/receipts", {
      method: "POST",
      body: JSON.stringify(value),
    }),
  assignOrder: (value: {
    orderNumber: string;
    warehouseId: number;
    sku: string;
    batchCode: string;
    quantity: number;
  }) =>
    request<Order>("/api/orders", {
      method: "POST",
      body: JSON.stringify(value),
    }),
};
