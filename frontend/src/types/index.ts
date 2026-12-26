export type Role = 'ADMIN' | 'USER';
export type Department = 'STORE' | 'PRODUCTION' | 'QUALITY' | 'ALL';

export interface AuthSession {
  userId?: number;
  token: string;
  tokenType: string;
  username: string;
  fullName?: string;
  role: Role;
  department: Department;
  expiresAt?: string;
}

export interface UserRecord {
  id: number;
  username: string;
  email: string;
  fullName: string;
  role: Role;
  department: Department;
  active: boolean;
  createdAt: string;
}

export interface Product {
  id: number;
  productNumber: string;
  productName: string;
  description?: string;
  active: boolean;
  createdAt: string;
}

export interface ComponentMaster {
  id: number;
  componentNumber: string;
  description: string;
  unit: string;
  active: boolean;
  createdAt: string;
}

export interface Supplier {
  id: number;
  supplierCode: string;
  supplierName: string;
  contactPerson?: string;
  phone?: string;
  email?: string;
  address?: string;
  active: boolean;
  createdAt: string;
}

export interface BomItem {
  id: number;
  bomId?: number;
  bomNumber?: string;
  panelNumber?: string;
  plantNumber?: string;
  productNumber?: string;
  bomRevision?: string;
  bomStatus?: string;
  itemNumber: string;
  lineItemNumber?: string;
  unitIndex?: number;
  unitTotal?: number;
  requiredLineQty?: number;
  batchQr?: boolean;
  componentNumber: string;
  description: string;
  quantity: number;
  unit: string;
  qrCodeId: string;
  qrCodeBase64?: string;
  compactQrCodeBase64?: string;
}

export interface StickerPrintHistory {
  id: number;
  bomId: number;
  bomNumber: string;
  panelNumber: string;
  requestNumber?: string;
  qrCodeId: string;
  componentNumber: string;
  printType: string;
  copyNumber: number;
  reprintReason?: string;
  printerName?: string;
  printedBy: string;
  printedAt: string;
}

export interface StationComponentRequirement {
  id: number;
  productNumber: string;
  stationId: number;
  stationCode: string;
  stationName: string;
  sequenceNo: number;
  componentNumber: string;
  requiredQuantity: number;
  createdAt: string;
}

export interface PrinterConfiguration {
  id?: number;
  configName: string;
  printerModel: string;
  paperMode: 'thermal' | 'sheet';
  dpi: number;
  widthMm: number;
  heightMm: number;
  offsetXMm: number;
  offsetYMm: number;
  showCompanyHeader: boolean;
  updatedBy?: string;
  updatedAt?: string;
}

export interface Bom {
  id: number;
  bomNumber: string;
  panelNumber: string;
  plantNumber: string;
  productNumber?: string;
  description?: string;
  revision?: string;
  status: string;
  uploadedBy?: string;
  uploadedAt: string;
  items: BomItem[];
}

export interface BomPreview {
  valid: boolean;
  bomNumber: string;
  panelNumber: string;
  plantNumber: string;
  productNumber?: string;
  revision?: string;
  totalRows: number;
  totalPhysicalParts?: number;
  errors: Array<{ rowNumber: number; field: string; code: string; message: string }>;
  items: Array<{
    rowNumber: number;
    panelNumber?: string;
    plantNumber: string;
    itemNumber: string;
    componentNumber: string;
    description: string;
    quantity: number;
    unit: string;
  }>;
}

export interface StockBalance {
  id: number;
  componentNumber: string;
  componentDescription?: string;
  plantNumber: string;
  storageLocation?: string;
  batchNumber: string;
  unit: string;
  onHandQty: number;
  reservedQty: number;
  availableQty: number;
  minStockQty: number;
  lowStock: boolean;
  updatedAt: string;
}

export interface StockTransaction {
  id: number;
  transactionNumber: string;
  transactionType: 'RECEIPT' | 'ISSUE' | 'RETURN' | 'ADJUSTMENT';
  componentNumber: string;
  plantNumber: string;
  batchNumber: string;
  quantity: number;
  unit: string;
  referenceType?: string;
  referenceId?: string;
  supplierCode?: string;
  userId: string;
  occurredAt: string;
  reason?: string;
}

export interface MaterialIssue {
  id: number;
  issueNumber: string;
  productionOrderId: number;
  productionOrderNumber: string;
  componentNumber: string;
  plantNumber: string;
  batchNumber: string;
  unit: string;
  issuedQty: number;
  returnedQty: number;
  status: string;
  issuedBy: string;
  issuedAt: string;
  remarks?: string;
  reversedBy?: string;
  reversedAt?: string;
  reversalReason?: string;
}

export interface StoreMaterialRequestItem {
  id: number;
  bomItemId?: number;
  itemNumber: string;
  componentNumber: string;
  description: string;
  quantity: number;
  unit: string;
  qrCodeId: string;
  batchQr?: boolean;
  checked: boolean;
  checkedBy?: string;
  checkedAt?: string;
  qrVerified?: boolean;
  qrVerifiedBy?: string;
  qrVerifiedAt?: string;
}

export interface StoreMaterialRequest {
  id: number;
  requestNumber: string;
  productionOrderId: number;
  orderNumber: string;
  panelNumber: string;
  plantNumber: string;
  bomId?: number;
  bomNumber: string;
  bomRevision?: string;
  status: 'PENDING' | 'COMPLETED' | string;
  requestedBy: string;
  requestedAt: string;
  completedBy?: string;
  completedAt?: string;
  remarks?: string;
  items: StoreMaterialRequestItem[];
}

export interface Station {
  id: number;
  stationCode: string;
  stationName: string;
  sequenceOrder: number;
  active: boolean;
  createdBy?: string;
  createdAt: string;
}

export interface ProductionOrderLine {
  id: number;
  bomItemId: number;
  itemNumber: string;
  componentNumber: string;
  description: string;
  requiredQty: number;
  assignedQty: number;
  unit: string;
  qrCodeId: string;
  batchQr?: boolean;
  assigned: boolean;
  allocatedStationId?: number;
  allocatedStationName?: string;
  stationId?: number;
  stationName?: string;
  consumptionMethod?: string;
  scannedBy?: string;
  scannedAt?: string;
}

export interface OrderStationStatus {
  id: number;
  stationId: number;
  stationName: string;
  assignedOperator?: string;
  status: 'PENDING' | 'IN_PROGRESS' | 'STATION_COMPLETED' | string;
  completedBy?: string;
  completedAt?: string;
}

export interface ProductionOrder {
  id: number;
  orderNumber: string;
  productNumber?: string;
  panelNumber: string;
  plantNumber: string;
  bomId: number;
  bomNumber: string;
  bomRevision?: string;
  plannedQty: number;
  status: string;
  assignedOperator?: string;
  createdBy: string;
  createdAt: string;
  storeSubmittedAt?: string;
  startedAt?: string;
  completedAt?: string;
  completedBy?: string;
  storeRequestNumber?: string;
  storeCompletedBy?: string;
  storeCompletedAt?: string;
  materialReceivedBy?: string;
  materialReceivedAt?: string;
  exceptionApproved: boolean;
  exceptionReason?: string;
  exceptionApprovedBy?: string;
  lines: ProductionOrderLine[];
  stationStatuses?: OrderStationStatus[];
}

export interface ComponentAssignment {
  id: number;
  productionOrderId: number;
  orderNumber: string;
  panelNumber: string;
  bomItemRef: number;
  itemNumber: string;
  qrCodeId: string;
  componentNumber: string;
  componentDescription: string;
  assignedQty: number;
  unit: string;
  storeIssueRef?: string;
  stationId?: number;
  stationName?: string;
  consumptionMethod?: string;
  scannedBy: string;
  scannedAt: string;
  status: string;
}

export interface ProductionEvent {
  id: number;
  orderId: number;
  orderNumber: string;
  eventType: string;
  actorId: string;
  eventTime: string;
  remarks?: string;
}

export interface QaInspectionItem {
  id?: number;
  checkCode: string;
  checkName: string;
  componentNumber?: string;
  qrCodeId?: string;
  stationName?: string;
  usedByOperator?: string;
  scannedAt?: string;
  specification?: string;
  measuredValue?: string;
  unit?: string;
  result: 'PENDING' | 'VERIFIED' | 'FAILED' | 'PASS' | 'FAIL' | 'NA';
  rejectionReason?: string;
  remarks?: string;
  verifiedBy?: string;
  verifiedAt?: string;
}

export interface QaInspection {
  id: number;
  inspectionNumber: string;
  productionOrderId: number;
  orderNumber: string;
  productNumber?: string;
  panelNumber: string;
  plantNumber?: string;
  bomNumber: string;
  attemptNumber: number;
  result: 'PASS' | 'FAIL';
  status: string;
  disposition: string;
  inspectorId: string;
  inspectedAt: string;
  remarks?: string;
  parentInspectionId?: number;
  items: QaInspectionItem[];
}

export interface NonConformance {
  id: number;
  ncrNumber: string;
  inspectionId: number;
  inspectionNumber: string;
  productionOrderId: number;
  orderNumber: string;
  defectCode: string;
  description: string;
  severity: string;
  disposition: string;
  status: string;
  actionRemarks?: string;
  createdBy: string;
  createdAt: string;
  closedBy?: string;
  closedAt?: string;
}

export interface GenealogyLink {
  id: number;
  bomItemRef: number;
  itemNumber: string;
  componentNumber: string;
  componentDescription: string;
  qrCodeId: string;
  requiredQty: number;
  assignedQty: number;
  unit: string;
  storeIssueRef?: string;
  stationName?: string;
  consumptionMethod?: string;
  lifecycleStatus?: 'ACTIVE' | 'REPLACED' | string;
  scannedBy?: string;
  scannedAt?: string;
}

export interface ComponentReplacement {
  id: number;
  genealogyLinkId: number;
  originalChildPartId: string;
  originalComponentId: string;
  originalComponentDescription: string;
  replacementChildPartId: string;
  replacementComponentId: string;
  replacementDate: string;
  replacementReason: string;
  replacedBy: string;
  serviceReference: string;
  recordedBy: string;
  recordedAt: string;
}

export interface EnterpriseAuditEvent {
  id: number;
  userId: string;
  userRole: string;
  department: string;
  action: string;
  previousStatus?: string;
  newStatus?: string;
  occurredAt: string;
  requestNumber?: string;
  productSerialNumber?: string;
  panelNumber?: string;
  details?: string;
}

export interface TraceabilityEvent {
  id: number;
  eventType: string;
  sourceService: string;
  sourceReference?: string;
  actorId?: string;
  eventTime: string;
  payloadSnapshot?: string;
}

export interface FinishedProduct {
  id: number;
  productUid: string;
  serialNumber?: string;
  productNumber?: string;
  panelNumber: string;
  plantNumber: string;
  productionOrderId: number;
  productionOrderNumber: string;
  bomId?: number;
  bomNumber: string;
  bomRevision?: string;
  mainQrId: string;
  finalQrText?: string;
  mainQrBase64?: string;
  productionStartedAt?: string;
  productionCompletedAt?: string;
  productionOperator?: string;
  storeRequestNumber?: string;
  storeIssuedBy?: string;
  storeIssuedAt?: string;
  qaStatus: string;
  latestInspectionNumber?: string;
  qaInspector?: string;
  qaInspectedAt?: string;
  releaseStatus: string;
  releasedBy: string;
  deliveryStatus?: 'NOT_DELIVERED' | 'DELIVERED' | string;
  deliveryDate?: string;
  customerName?: string;
  deliveryReferenceNumber?: string;
  deliveredBy?: string;
  deliveryRecordedAt?: string;
  hasReplacement?: boolean;
  latestReplacementAt?: string;
  replacementCount?: number;
  createdAt: string;
  componentCount?: number;
  genealogyLinks?: GenealogyLink[];
  replacements?: ComponentReplacement[];
  events?: TraceabilityEvent[];
  qaHistory?: QaInspection[];
}

export interface ApiErrorPayload {
  timestamp?: string;
  status: number;
  code: string;
  message: string;
  path?: string;
  details?: Record<string, unknown>;
}
