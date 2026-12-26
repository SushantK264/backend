import React from 'react';
import { masterApi, traceabilityApi } from '../../api/client';
import { DEFAULT_STICKER_COMPANY } from '../../components/ComponentStickerLabel';
import type { Bom, FinishedProduct, ProductionOrder, ProductionOrderLine } from '../../types';

export const DRAFT_REQUEST_STATUSES = new Set(['BOM_UPLOADED', 'DRAFT']);
export const WAITING_STORE_STATUSES = new Set(['WAITING_FOR_STORE', 'STORE_PENDING', 'MATERIAL_PICKING']);
export const ASSEMBLY_STATUSES = new Set([
  'MATERIAL_ISSUED',
  'MATERIAL_RECEIVED',
  'ASSEMBLY_IN_PROGRESS',
  'IN_PRODUCTION',
  'IN_PROGRESS',
  'REWORK',
  'REJECTED',
  'QA_FAIL',
  'RELEASED',
]);

export interface BomValidationErrorRow {
  rowNumber?: number;
  field?: string;
  code?: string;
  message: string;
}

const DISCRETE_PIECE_UNITS = new Set([
  'NO',
  'NOS',
  'PC',
  'PCS',
  'PCE',
  'EA',
  'EACH',
  'UNIT',
  'UNITS',
  'U',
  'SET',
  'SETS',
  'PAIR',
  'PAIRS',
  'PKT',
  'PACK',
  'PACKS',
  'BOX',
  'BOXES',
  'KIT',
  'KITS',
  'BAG',
  'BAGS',
  'CARD',
  'NUM',
  'QTY',
]);

export function supportsDuplicateQr(
  quantity: number | string | null | undefined,
  unit: string | null | undefined
): boolean {
  const q = Number(quantity);
  if (!Number.isFinite(q) || !Number.isInteger(q) || q < 2) return false;
  const normalizedUnit = (unit || '').trim().toUpperCase().replace(/\.+$/g, '');
  return DISCRETE_PIECE_UNITS.has(normalizedUnit);
}

export function stickerCountForLine(line: ProductionOrderLine): number {
  if (!line.batchQr || !supportsDuplicateQr(line.requiredQty, line.unit)) return 1;
  const q = Number(line.requiredQty);
  return Math.min(500, q);
}

export function totalStickersForOrder(order: ProductionOrder): number {
  return order.lines.reduce((acc, line) => acc + stickerCountForLine(line), 0);
}

export interface StickerDispatchResult {
  mode: 'PRINTED' | 'DOWNLOAD_PDF';
  printed: boolean;
  printerName?: string | null;
  count: number;
  message: string;
}

export function triggerBlobDownload(blob: Blob, filename: string): void {
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = filename;
  document.body.appendChild(a);
  a.click();
  document.body.removeChild(a);
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}

export async function executeDirectStickerPrint(bom: Bom, reqNumber?: string): Promise<StickerDispatchResult> {
  const smart = await masterApi.smartPrintBomStickers(bom.id, reqNumber);
  if (smart.printed) {
    return {
      mode: 'PRINTED',
      printed: true,
      printerName: smart.printerName,
      count: smart.stickerCount,
      message: `Printed ${smart.stickerCount} QR sticker(s) (${smart.widthMm}×${smart.heightMm}mm) on ${smart.printerName || 'connected printer'}.`,
    };
  }
  const pdfBlob = await masterApi.downloadStickersPdf(bom.id);
  const safePanel = (bom.panelNumber || String(bom.id)).replace(/[^a-zA-Z0-9_-]+/g, '-');
  triggerBlobDownload(pdfBlob, `QR-Stickers-${safePanel}.pdf`);
  return {
    mode: 'DOWNLOAD_PDF',
    printed: false,
    printerName: null,
    count: smart.stickerCount,
    message: `No printer connected — downloaded ${smart.widthMm}×${smart.heightMm}mm QR stickers PDF (${smart.stickerCount} page(s), 1 QR per page).`,
  };
}

export async function executeFinalProductStickerPrint(product: FinishedProduct): Promise<StickerDispatchResult> {
  const count = product.componentCount || product.genealogyLinks?.length || 0;
  const smart = await masterApi.smartPrintCustomSticker({
    companyName: `${DEFAULT_STICKER_COMPANY} — FINAL`,
    panelNumber: product.panelNumber,
    componentId: product.qaInspector ? `QA: ${product.qaInspector}` : 'QA APPROVED',
    description: `PROD #: ${product.productUid}`,
    quantityText: `${count} PARTS`,
    qrText: product.finalQrText || product.mainQrId,
    displayId: product.mainQrId,
  });
  if (smart.printed) {
    return {
      mode: 'PRINTED',
      printed: true,
      printerName: smart.printerName,
      count: 1,
      message: `Printed Final Product QR sticker (${smart.widthMm}×${smart.heightMm}mm) on ${smart.printerName || 'connected printer'}.`,
    };
  }
  const pdfBlob = await traceabilityApi.downloadFinalStickerPdf(product.productUid);
  triggerBlobDownload(pdfBlob, `Final-QR-Sticker-${product.productUid}.pdf`);
  return {
    mode: 'DOWNLOAD_PDF',
    printed: false,
    printerName: null,
    count: 1,
    message: `No printer connected — downloaded ${smart.widthMm}×${smart.heightMm}mm Final QR sticker PDF (1 page).`,
  };
}

interface DeleteOrderModalProps {
  order: ProductionOrder | null;
  busy: boolean;
  onCancel: () => void;
  onConfirm: () => void;
}

export const DeleteOrderModal: React.FC<DeleteOrderModalProps> = ({
  order,
  busy,
  onCancel,
  onConfirm,
}) => {
  if (!order) return null;
  return (
    <div className="modal-backdrop">
      <div className="modal-card" style={{ maxWidth: 420 }}>
        <div className="modal-header">
          <h3 className="card-title">Delete Request</h3>
          <button type="button" className="btn btn-secondary btn-sm" onClick={onCancel}>
            Close
          </button>
        </div>
        <div className="modal-body">
          <p style={{ margin: 0, fontSize: 13.5 }}>
            Delete Request <strong className="mono">{order.orderNumber}</strong> (Panel{' '}
            <strong className="mono">{order.panelNumber}</strong>)?
          </p>
        </div>
        <div className="modal-footer">
          <button type="button" className="btn btn-secondary" onClick={onCancel}>
            Cancel
          </button>
          <button type="button" className="btn btn-danger" disabled={busy} onClick={onConfirm}>
            Delete
          </button>
        </div>
      </div>
    </div>
  );
};
