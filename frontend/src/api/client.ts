import type {
  ApiErrorPayload,
  AuthSession,
  Bom,
  BomItem,
  BomPreview,
  ComponentAssignment,
  ComponentMaster,
  EnterpriseAuditEvent,
  FinishedProduct,
  MaterialIssue,
  NonConformance,
  PrinterConfiguration,
  Product,
  ProductionEvent,
  ProductionOrder,
  QaInspection,
  Station,
  StationComponentRequirement,
  StickerPrintHistory,
  StockBalance,
  StockTransaction,
  StoreMaterialRequest,
  Supplier,
  UserRecord,
} from '../types';

export class ApiClientError extends Error {
  status: number;
  code: string;
  details?: Record<string, unknown>;

  constructor(payload: ApiErrorPayload) {
    super(payload.message || 'Request failed');
    this.status = payload.status;
    this.code = payload.code || 'REQUEST_FAILED';
    this.details = payload.details;
  }
}

const TOKEN_KEY = 'unitech_auth_session';

export function getStoredSession(): AuthSession | null {
  try {
    const raw = localStorage.getItem(TOKEN_KEY);
    return raw ? (JSON.parse(raw) as AuthSession) : null;
  } catch {
    return null;
  }
}

export function setStoredSession(session: AuthSession | null) {
  if (session) {
    localStorage.setItem(TOKEN_KEY, JSON.stringify(session));
  } else {
    localStorage.removeItem(TOKEN_KEY);
  }
}

async function request<T>(path: string, options: RequestInit = {}): Promise<T> {
  const session = getStoredSession();
  const headers = new Headers(options.headers || {});
  if (session?.token && !headers.has('Authorization')) {
    headers.set('Authorization', `Bearer ${session.token}`);
  }
  if (!headers.has('X-Correlation-Id')) {
    headers.set('X-Correlation-Id', crypto.randomUUID ? crypto.randomUUID() : `${Date.now()}`);
  }
  if (options.body && !(options.body instanceof FormData) && !headers.has('Content-Type')) {
    headers.set('Content-Type', 'application/json');
  }

  let res: Response;
  try {
    res = await fetch(path, { ...options, headers });
  } catch {
    throw new ApiClientError({
      status: 0,
      code: 'NETWORK_ERROR',
      message: 'Unable to reach server. Please check connection and try again.',
    });
  }
  if (!res.ok) {
    let payload: ApiErrorPayload = {
      status: res.status,
      code: res.status === 401 ? 'UNAUTHORIZED' : res.status === 403 ? 'FORBIDDEN' : 'REQUEST_FAILED',
      message: res.status === 401 ? 'Please sign in again.' : res.statusText || 'Action could not be completed.',
    };
    try {
      const data = await res.json();
      payload = { ...payload, ...data };
    } catch {
      // keep default
    }
    throw new ApiClientError(payload);
  }

  if (res.status === 204) {
    return undefined as T;
  }

  const contentType = res.headers.get('content-type') || '';
  if (contentType.includes('application/json')) {
    return (await res.json()) as T;
  }
  return (await res.text()) as unknown as T;
}

async function downloadBinary(path: string): Promise<Blob> {
  const session = getStoredSession();
  const headers = new Headers();
  if (session?.token) {
    headers.set('Authorization', `Bearer ${session.token}`);
  }
  const res = await fetch(path, { headers });
  if (!res.ok) {
    let message = 'Download failed';
    try {
      const data = await res.json();
      message = data.message || message;
    } catch {
      // ignore
    }
    throw new ApiClientError({ status: res.status, code: 'DOWNLOAD_ERROR', message });
  }
  return res.blob();
}

export const authApi = {
  login: (username: string, password: string) =>
    request<AuthSession>('/api/auth/login', {
      method: 'POST',
      body: JSON.stringify({ username, password }),
    }),
  register: (payload: { username: string; email: string; password: string; fullName: string }) =>
    request<UserRecord>('/api/auth/register', {
      method: 'POST',
      body: JSON.stringify(payload),
    }),
  me: () => request<UserRecord>('/api/auth/me'),
  logout: () => request<{ message: string }>('/api/auth/logout', { method: 'POST' }),
  changePassword: (oldPassword: string, newPassword: string) =>
    request<{ message: string }>('/api/auth/change-password', {
      method: 'POST',
      body: JSON.stringify({ oldPassword, newPassword }),
    }),
  getUsers: () => request<UserRecord[]>('/api/admin/users'),
  createUser: (payload: {
    username: string;
    email: string;
    password: string;
    fullName: string;
    role: string;
    department: string;
  }) => request<UserRecord>('/api/admin/users', { method: 'POST', body: JSON.stringify(payload) }),
  updateUser: (id: number, payload: { fullName: string; email: string; role: string; department: string; password?: string }) =>
    request<UserRecord>(`/api/admin/users/${id}`, { method: 'PUT', body: JSON.stringify(payload) }),
  toggleUserStatus: (id: number, active: boolean) =>
    request<UserRecord>(`/api/admin/users/${id}/status?active=${active}`, { method: 'PATCH' }),
  deleteUser: (id: number) =>
    request<UserRecord>(`/api/admin/users/${id}`, { method: 'DELETE' }),
  getAuditLogs: () => request<Array<{
    id: number;
    actorUsername: string;
    action: string;
    entityType: string;
    entityId: string;
    details: string;
    occurredAt: string;
  }>>('/api/admin/audit-logs'),
};

export const masterApi = {
  getSummary: () => request<Record<string, number>>('/api/master-data/summary'),
  getAuditLogs: () => request<Array<{
    id: number;
    actorUsername: string;
    action: string;
    entityType: string;
    entityId: string;
    details: string;
    occurredAt: string;
  }>>('/api/master-data/audit-logs'),
  getProducts: () => request<Product[]>('/api/products'),
  createProduct: (p: { productNumber: string; productName: string; description?: string }) =>
    request<Product>('/api/products', { method: 'POST', body: JSON.stringify(p) }),
  updateProduct: (id: number, p: { productNumber: string; productName: string; description?: string }) =>
    request<Product>(`/api/products/${id}`, { method: 'PUT', body: JSON.stringify(p) }),
  setProductStatus: (id: number, active: boolean) =>
    request<Product>(`/api/products/${id}/status?active=${active}`, { method: 'PATCH' }),
  getComponents: () => request<ComponentMaster[]>('/api/components'),
  createComponent: (c: { componentNumber: string; description: string; unit: string }) =>
    request<ComponentMaster>('/api/components', { method: 'POST', body: JSON.stringify(c) }),
  updateComponent: (id: number, c: { componentNumber: string; description: string; unit: string }) =>
    request<ComponentMaster>(`/api/components/${id}`, { method: 'PUT', body: JSON.stringify(c) }),
  setComponentStatus: (id: number, active: boolean) =>
    request<ComponentMaster>(`/api/components/${id}/status?active=${active}`, { method: 'PATCH' }),
  getSuppliers: () => request<Supplier[]>('/api/suppliers'),
  createSupplier: (s: Omit<Supplier, 'id' | 'active' | 'createdAt'>) =>
    request<Supplier>('/api/suppliers', { method: 'POST', body: JSON.stringify(s) }),
  updateSupplier: (id: number, s: Omit<Supplier, 'id' | 'active' | 'createdAt'>) =>
    request<Supplier>(`/api/suppliers/${id}`, { method: 'PUT', body: JSON.stringify(s) }),
  setSupplierStatus: (id: number, active: boolean) =>
    request<Supplier>(`/api/suppliers/${id}/status?active=${active}`, { method: 'PATCH' }),
  getBoms: () => request<Bom[]>('/api/boms'),
  getBomById: (id: number) => request<Bom>(`/api/boms/${id}`),
  getBomByNumber: (bomNumber: string) =>
    request<Bom>(`/api/boms/number/${encodeURIComponent(bomNumber)}`),
  updateBomStatus: (id: number, status: string) =>
    request<Bom>(`/api/boms/${id}/status?status=${encodeURIComponent(status)}`, { method: 'PATCH' }),
  previewBom: (formData: FormData) =>
    request<BomPreview>('/api/boms/preview', { method: 'POST', body: formData }),
  uploadBom: (formData: FormData) =>
    request<Bom>('/api/boms/upload', { method: 'POST', body: formData }),
  updateBom: (
    id: number,
    payload: {
      panelNumber: string;
      plantNumber: string;
      revision?: string;
      description?: string;
      items: Array<{
        id?: number;
        itemNumber: string;
        componentNumber: string;
        description: string;
        quantity: number;
        unit: string;
      }>;
    }
  ) => request<Bom>(`/api/boms/${id}`, { method: 'PUT', body: JSON.stringify(payload) }),
  deleteBom: (id: number) => request<void>(`/api/boms/${id}`, { method: 'DELETE' }),
  configureQrModes: (id: number, modes: Array<{ componentNumber: string; batchQr: boolean }>) =>
    request<Bom>(`/api/boms/${id}/qr-modes`, { method: 'PUT', body: JSON.stringify({ modes }) }),
  lookupQr: (qrCodeId: string) =>
    request<BomItem>(`/api/boms/items/qr/${encodeURIComponent(qrCodeId)}`),
  renderQrImage: (text: string) =>
    request<{ text: string; qrCodeBase64: string }>(`/api/boms/qr-image?text=${encodeURIComponent(text)}`),
  recordStickerPrint: (payload: {
    bomId?: number;
    requestNumber?: string;
    printType: string;
    reprintReason?: string;
    printerName?: string;
    qrCodeIds: string[];
  }) => request<StickerPrintHistory[]>('/api/boms/stickers/print-log', {
    method: 'POST',
    body: JSON.stringify(payload),
  }),
  getStickerHistoryByBom: (bomId: number) =>
    request<StickerPrintHistory[]>(`/api/boms/${bomId}/sticker-history`),
  getStickerCountsByBom: (bomId: number) =>
    request<Record<string, number>>(`/api/boms/${bomId}/sticker-counts`),
  getPrinterConfig: () => request<PrinterConfiguration>('/api/boms/printer-config'),
  getPrinterStatus: () =>
    request<{
      connected: boolean;
      printerName: string | null;
      portName?: string | null;
      availablePhysicalPrinters: string[];
    }>('/api/boms/printer-status'),
  updatePrinterConfig: (payload: Partial<PrinterConfiguration>) =>
    request<PrinterConfiguration>('/api/boms/printer-config', {
      method: 'PUT',
      body: JSON.stringify(payload),
    }),
  downloadStickersPdf: (bomId: number) =>
    downloadBinary(`/api/boms/${bomId}/stickers/pdf`),
  smartPrintBomStickers: (bomId: number, requestNumber?: string) =>
    request<{
      mode: 'PRINTED' | 'DOWNLOAD_PDF';
      printed: boolean;
      printerName: string | null;
      stickerCount: number;
      panelNumber: string;
      widthMm: number;
      heightMm: number;
    }>(`/api/boms/${bomId}/stickers/smart-print`, {
      method: 'POST',
      body: JSON.stringify({ requestNumber }),
    }),
  smartPrintCustomSticker: (payload: {
    companyName?: string;
    panelNumber: string;
    componentId: string;
    description: string;
    quantityText: string;
    qrText: string;
    displayId?: string;
  }) =>
    request<{
      mode: 'PRINTED' | 'DOWNLOAD_PDF';
      printed: boolean;
      printerName: string | null;
      stickerCount: number;
      widthMm: number;
      heightMm: number;
    }>('/api/boms/stickers/smart-print-custom', {
      method: 'POST',
      body: JSON.stringify(payload),
    }),
  getStationConfigs: () =>
    request<StationComponentRequirement[]>('/api/station-configurations'),
  getProductStationConfigs: (productNumber: string) =>
    request<StationComponentRequirement[]>(`/api/products/${encodeURIComponent(productNumber)}/station-configurations`),
  createStationConfig: (payload: {
    productNumber: string;
    stationId: number;
    stationCode: string;
    stationName: string;
    sequenceNo?: number;
    componentNumber: string;
    requiredQuantity: number;
  }) =>
    request<StationComponentRequirement>('/api/station-configurations', {
      method: 'POST',
      body: JSON.stringify(payload),
    }),
  deleteStationConfig: (id: number) =>
    request<void>(`/api/station-configurations/${id}`, { method: 'DELETE' }),
};

export const storeApi = {
  getSummary: () => request<Record<string, unknown>>('/api/store/reports/summary'),
  getStock: (params?: { componentNumber?: string; plant?: string; batch?: string; lowStock?: boolean }) => {
    const q = new URLSearchParams();
    if (params?.componentNumber) q.set('componentNumber', params.componentNumber);
    if (params?.plant) q.set('plant', params.plant);
    if (params?.batch) q.set('batch', params.batch);
    if (params?.lowStock) q.set('lowStock', 'true');
    const qs = q.toString();
    return request<StockBalance[]>(`/api/store/stock${qs ? `?${qs}` : ''}`);
  },
  getTransactions: (params?: { type?: string; componentNumber?: string; referenceId?: string }) => {
    const q = new URLSearchParams();
    if (params?.type) q.set('type', params.type);
    if (params?.componentNumber) q.set('componentNumber', params.componentNumber);
    if (params?.referenceId) q.set('referenceId', params.referenceId);
    const qs = q.toString();
    return request<StockTransaction[]>(`/api/store/transactions${qs ? `?${qs}` : ''}`);
  },
  receiveMaterial: (payload: Record<string, unknown>) =>
    request<StockTransaction>('/api/store/receipts', { method: 'POST', body: JSON.stringify(payload) }),
  issueMaterial: (payload: Record<string, unknown>) =>
    request<MaterialIssue>('/api/store/issues', { method: 'POST', body: JSON.stringify(payload) }),
  getIssues: (orderId?: number) =>
    request<MaterialIssue[]>(`/api/store/issues${orderId ? `?orderId=${orderId}` : ''}`),
  getOrderIssuesSummary: (orderId: number) =>
    request<{
      productionOrderId: number;
      issues: MaterialIssue[];
      netIssuedByComponent: Record<string, number>;
      latestIssueRefByComponent: Record<string, string>;
    }>(`/api/store/issues/order/${orderId}`),
  reverseIssue: (id: number, payload: { quantity?: number; reason: string }) =>
    request<MaterialIssue>(`/api/store/issues/${id}/reverse`, {
      method: 'POST',
      body: JSON.stringify(payload),
    }),
  adjustStock: (payload: Record<string, unknown>) =>
    request<StockTransaction>('/api/store/adjustments', {
      method: 'POST',
      body: JSON.stringify(payload),
    }),
  createRequest: (productionOrderId: number, remarks?: string) =>
    request<StoreMaterialRequest>('/api/store/requests', {
      method: 'POST',
      body: JSON.stringify({ productionOrderId, remarks }),
    }),
  getRequests: (status = 'PENDING') =>
    request<StoreMaterialRequest[]>(`/api/store/requests?status=${encodeURIComponent(status)}`),
  getRequestById: (id: number) =>
    request<StoreMaterialRequest>(`/api/store/requests/${id}`),
  toggleRequestItem: (requestId: number, itemId: number, checked: boolean) =>
    request<StoreMaterialRequest>(`/api/store/requests/${requestId}/items/${itemId}?checked=${checked}`, {
      method: 'PATCH',
    }),
  checkAllRequestItems: (requestId: number, checked = true) =>
    request<StoreMaterialRequest>(`/api/store/requests/${requestId}/check-all?checked=${checked}`, {
      method: 'POST',
    }),
  completeRequest: (requestId: number) =>
    request<StoreMaterialRequest>(`/api/store/requests/${requestId}/complete`, {
      method: 'POST',
    }),
  updateRequestRemarks: (requestId: number, remarks: string) =>
    request<StoreMaterialRequest>(`/api/store/requests/${requestId}/remarks`, {
      method: 'PATCH',
      body: JSON.stringify({ remarks }),
    }),
  verifyRequestQr: (requestId: number, qrCodeId: string) =>
    request<StoreMaterialRequest>(`/api/store/requests/${requestId}/verify-qr`, {
      method: 'POST',
      body: JSON.stringify({ qrCodeId }),
    }),
  getDashboardSummary: () =>
    request<Record<string, number>>('/api/store/requests/dashboard'),
};

export const productionApi = {
  getSummary: () => request<Record<string, unknown>>('/api/production/reports/summary'),
  getStations: (activeOnly = false) =>
    request<Station[]>(`/api/production/stations?activeOnly=${activeOnly}`),
  getUsedStationIds: () => request<number[]>('/api/production/stations/usage'),
  createStation: (payload: { stationCode: string; stationName: string; sequenceOrder?: number; active?: boolean }) =>
    request<Station>('/api/production/stations', { method: 'POST', body: JSON.stringify(payload) }),
  updateStation: (id: number, payload: { stationCode: string; stationName: string; sequenceOrder?: number; active?: boolean }) =>
    request<Station>(`/api/production/stations/${id}`, { method: 'PUT', body: JSON.stringify(payload) }),
  deleteStation: (id: number) =>
    request<void>(`/api/production/stations/${id}`, { method: 'DELETE' }),
  getOrders: (status?: string, panelNumber?: string) => {
    const q = new URLSearchParams();
    if (status) q.set('status', status);
    if (panelNumber) q.set('panelNumber', panelNumber);
    const qs = q.toString();
    return request<ProductionOrder[]>(`/api/production/orders${qs ? `?${qs}` : ''}`);
  },
  getOrder: (id: number) => request<ProductionOrder>(`/api/production/orders/${id}`),
  createOrder: (payload: Record<string, unknown>) =>
    request<ProductionOrder>('/api/production/orders', { method: 'POST', body: JSON.stringify(payload) }),
  updateOrder: (
    id: number,
    payload: { panelNumber?: string; bomRevision?: string; assignedOperator?: string; remarks?: string }
  ) => request<ProductionOrder>(`/api/production/orders/${id}`, { method: 'PUT', body: JSON.stringify(payload) }),
  deleteOrder: (id: number) => request<void>(`/api/production/orders/${id}`, { method: 'DELETE' }),
  releaseOrder: (id: number) =>
    request<ProductionOrder>(`/api/production/orders/${id}/release`, { method: 'POST' }),
  startOrder: (id: number) =>
    request<ProductionOrder>(`/api/production/orders/${id}/start`, { method: 'POST' }),
  scanComponent: (
    id: number,
    qrCodeId: string,
    station?: { stationId?: number; stationName?: string; method?: 'QR_SCAN' | 'MANUAL_ENTRY' },
    idempotencyKey?: string
  ) =>
    request<ComponentAssignment>(`/api/production/orders/${id}/scan`, {
      method: 'POST',
      body: JSON.stringify({
        qrCodeId,
        stationId: station?.stationId,
        stationName: station?.stationName,
        method: station?.method || 'QR_SCAN',
        idempotencyKey,
      }),
    }),
  sendToStore: (id: number, remarks?: string) =>
    request<ProductionOrder>(`/api/production/orders/${id}/send-to-store`, {
      method: 'POST',
      body: JSON.stringify({ remarks: remarks || '' }),
    }),
  configureQrModes: (id: number, modes: Array<{ componentNumber: string; batchQr: boolean }>) =>
    request<ProductionOrder>(`/api/production/orders/${id}/qr-modes`, {
      method: 'PUT',
      body: JSON.stringify({ modes }),
    }),
  receiveMaterial: (id: number) =>
    request<ProductionOrder>(`/api/production/orders/${id}/receive-material`, {
      method: 'POST',
    }),
  allocateStations: (
    id: number,
    payload: {
      autoDistribute?: boolean;
      lineAllocations?: Array<{ lineId: number; stationId: number }>;
      componentAllocations?: Array<{ componentNumber: string; stationId: number }>;
      stationOperators?: Record<number, string>;
    }
  ) =>
    request<ProductionOrder>(`/api/production/orders/${id}/allocations`, {
      method: 'PUT',
      body: JSON.stringify(payload),
    }),
  assignStationOperator: (id: number, stationId: number, operatorName: string) =>
    request<ProductionOrder>(`/api/production/orders/${id}/stations/${stationId}/operator`, {
      method: 'PUT',
      body: JSON.stringify({ operatorName }),
    }),
  validatePartForStation: (id: number, qrCodeId: string, stationId?: number) =>
    request<{
      valid: boolean;
      errorCode?: string;
      message: string;
      qrCodeId: string;
      itemNumber?: string;
      componentNumber?: string;
      description?: string;
      quantity?: number;
      unit?: string;
      batchQr?: boolean;
      allocatedStationId?: number;
      allocatedStationName?: string;
      alreadyAssigned?: boolean;
      orderNumber?: string;
      panelNumber?: string;
    }>(`/api/production/orders/${id}/validate-part`, {
      method: 'POST',
      body: JSON.stringify({ qrCodeId, stationId }),
    }),
  completeStation: (id: number, stationId: number) =>
    request<ProductionOrder>(`/api/production/orders/${id}/stations/${stationId}/complete`, {
      method: 'POST',
    }),
  undoLineScan: (orderId: number, lineId: number) =>
    request<ProductionOrder>(`/api/production/orders/${orderId}/lines/${lineId}/scan`, {
      method: 'DELETE',
    }),
  approveException: (id: number, reason: string) =>
    request<ProductionOrder>(`/api/production/orders/${id}/exception`, {
      method: 'POST',
      body: JSON.stringify({ reason }),
    }),
  completeOrder: (id: number) =>
    request<ProductionOrder>(`/api/production/orders/${id}/complete`, { method: 'POST' }),
  reopenOrder: (id: number, reason: string) =>
    request<ProductionOrder>(`/api/production/orders/${id}/reopen`, {
      method: 'POST',
      body: JSON.stringify({ reason }),
    }),
  getOrderComponents: (id: number) =>
    request<ComponentAssignment[]>(`/api/production/orders/${id}/components`),
  getOrderEvents: (id: number) =>
    request<ProductionEvent[]>(`/api/production/orders/${id}/events`),
};

export const qaApi = {
  getSummary: () => request<Record<string, unknown>>('/api/qa/reports/summary'),
  getInspections: () => request<QaInspection[]>('/api/qa/inspections'),
  getOrderInspections: (orderId: number) =>
    request<QaInspection[]>(`/api/qa/orders/${orderId}/inspections`),
  startOrResumeInspection: (orderId: number) =>
    request<QaInspection>(`/api/qa/orders/${orderId}/start`, { method: 'POST' }),
  updateInspectionItem: (
    inspectionId: number,
    itemId: number,
    result: 'PENDING' | 'VERIFIED' | 'FAILED',
    rejectionReason?: string
  ) =>
    request<QaInspection>(`/api/qa/inspections/${inspectionId}/items/${itemId}`, {
      method: 'PATCH',
      body: JSON.stringify({ result, rejectionReason }),
    }),
  verifyAllItems: (inspectionId: number, verified = true) =>
    request<QaInspection>(`/api/qa/inspections/${inspectionId}/verify-all?verified=${verified}`, {
      method: 'POST',
    }),
  submitFinalApproval: (inspectionId: number, remarks?: string) =>
    request<QaInspection>(`/api/qa/inspections/${inspectionId}/approve`, {
      method: 'POST',
      body: JSON.stringify({ remarks }),
    }),
  submitRejection: (
    inspectionId: number,
    payload: { defectCode?: string; reason: string; severity?: string; disposition?: string }
  ) =>
    request<{ inspection: QaInspection; nonConformance: NonConformance }>(
      `/api/qa/inspections/${inspectionId}/reject`,
      { method: 'POST', body: JSON.stringify(payload) }
    ),
  createInspection: (payload: Record<string, unknown>) =>
    request<{ inspection: QaInspection; nonConformance?: NonConformance }>('/api/qa/inspections', {
      method: 'POST',
      body: JSON.stringify(payload),
    }),
  reinspect: (id: number, payload: Record<string, unknown>) =>
    request<{ inspection: QaInspection; nonConformance?: NonConformance }>(`/api/qa/inspections/${id}/reinspect`, {
      method: 'POST',
      body: JSON.stringify(payload),
    }),
  getNonConformances: () => request<NonConformance[]>('/api/qa/non-conformances'),
  updateDisposition: (id: number, payload: { disposition: string; actionRemarks?: string }) =>
    request<NonConformance>(`/api/qa/non-conformances/${id}/disposition`, {
      method: 'POST',
      body: JSON.stringify(payload),
    }),
};

export const traceabilityApi = {
  getSummary: () => request<Record<string, unknown>>('/api/traceability/reports/summary'),
  getProducts: () => request<FinishedProduct[]>('/api/traceability/products'),
  createFinishedProduct: (productionOrderId: number, idempotencyKey?: string) =>
    request<FinishedProduct>('/api/traceability/products', {
      method: 'POST',
      body: JSON.stringify({ productionOrderId, idempotencyKey }),
    }),
  deliverProduct: (
    productUid: string,
    payload: { customerName: string; deliveryReferenceNumber: string; deliveryDate?: string }
  ) =>
    request<FinishedProduct>(`/api/traceability/products/${encodeURIComponent(productUid)}/deliver`, {
      method: 'POST',
      body: JSON.stringify(payload),
    }),
  recordReplacement: (
    productUid: string,
    payload: {
      genealogyLinkId?: number;
      originalChildPartId: string;
      replacementChildPartId: string;
      replacementComponentId?: string;
      replacementDate?: string;
      replacementReason: string;
      replacedBy?: string;
      serviceReference: string;
    }
  ) =>
    request<FinishedProduct>(`/api/traceability/products/${encodeURIComponent(productUid)}/replacements`, {
      method: 'POST',
      body: JSON.stringify(payload),
    }),
  getAuditLogs: (params?: { requestNumber?: string; serialNumber?: string; department?: string; action?: string }) => {
    const q = new URLSearchParams();
    if (params?.requestNumber) q.set('requestNumber', params.requestNumber);
    if (params?.serialNumber) q.set('serialNumber', params.serialNumber);
    if (params?.department) q.set('department', params.department);
    if (params?.action) q.set('action', params.action);
    const qs = q.toString();
    return request<EnterpriseAuditEvent[]>(`/api/traceability/audit-logs${qs ? `?${qs}` : ''}`);
  },
  getByUid: (productUid: string) =>
    request<FinishedProduct>(`/api/traceability/products/${encodeURIComponent(productUid)}`),
  lookupSmart: (query: string) =>
    request<FinishedProduct>('/api/traceability/lookup', {
      method: 'POST',
      body: JSON.stringify({ query }),
    }),
  lookupMainQr: (mainQrId: string) =>
    request<FinishedProduct>(`/api/traceability/qr/${encodeURIComponent(mainQrId)}`),
  getByPanel: (panelNumber: string) =>
    request<FinishedProduct[]>(`/api/traceability/panels/${encodeURIComponent(panelNumber)}`),
  downloadPdf: (productUid: string) =>
    downloadBinary(`/api/traceability/products/${encodeURIComponent(productUid)}/report`),
  downloadFinalStickerPdf: (productUid: string) =>
    downloadBinary(`/api/traceability/products/${encodeURIComponent(productUid)}/sticker-pdf`),
  downloadExcel: (productUid: string) =>
    downloadBinary(`/api/traceability/products/${encodeURIComponent(productUid)}/report/excel`),
};
