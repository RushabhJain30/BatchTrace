export type Batch = {
  id: number;
  batchCode: string;
  supplierName: string;
  sku: string;
  productName: string;
  warehouseName: string;
  receivedQuantity: number;
  availableQuantity: number;
  recalled: boolean;
};

export type Order = {
  id: number;
  orderNumber: string;
  warehouseName: string;
  sku: string;
  productName: string;
  batchCode: string;
  quantity: number;
  fulfillmentStatus: "PACKED" | "SHIPPED";
  recallClassification: "CLEAR" | "STOP_DISPATCH" | "FOLLOW_UP";
  dispatchEligible: boolean;
  createdAt: string;
  dispatchedAt: string | null;
};

export type Recall = {
  id: number;
  batchCode: string;
  supplierName: string;
  sku: string;
  reason: string;
  createdAt: string;
  activatedAt: string;
  followUpOrders: Order[];
  stoppedOrders: Order[];
};

export type Dashboard = {
  warehouseName: string;
  batches: Batch[];
  orders: Order[];
};

export type ApiError = {
  code: string;
  message: string;
  timestamp: string;
};
