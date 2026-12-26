import React from 'react';
import type { FinishedProduct, PrinterConfiguration } from '../types';

export const DEFAULT_STICKER_COMPANY = 'UNI-TECH Automation Pvt.Ltd';

export interface StickerLabelData {
  id: string;
  companyName?: string;
  panelNumber: string;
  componentId: string;
  description: string;
  quantity: number | string;
  unit: string;
  batchQr?: boolean;
  uniqueChildPartId: string;
  qrBase64?: string;
}

export interface FinalStickerData {
  companyName?: string;
  productUid: string;
  panelNumber: string;
  qaInspector?: string;
  componentCount?: number;
  mainQrId: string;
  mainQrBase64?: string;
}

function escapeHtml(text: string): string {
  return String(text ?? '')
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&#39;');
}

/**
 * Generates an exact single-column print frame (100mm x 20mm stickers stacked linearly).
 * Applies persistent thermal/sheet printer configuration (paperMode, dimensions, offsets).
 */
export async function printStickerLabels(
  labels: StickerLabelData[],
  config?: Partial<PrinterConfiguration> | 'sheet' | 'thermal'
): Promise<void> {
  if (labels.length === 0) return;

  const cfg: Partial<PrinterConfiguration> =
    typeof config === 'string' ? { paperMode: config } : (config || {});

  const mode = cfg.paperMode || 'thermal';
  const widthMm = cfg.widthMm || 100;
  const heightMm = cfg.heightMm || 20;
  const offsetX = cfg.offsetXMm || 0;
  const offsetY = cfg.offsetYMm || 0;
  const showHeader = cfg.showCompanyHeader !== false;

  const stickerHtml = labels
    .map((label) => {
      const qrTag = label.qrBase64
        ? `<img class="sticker-qr-right" src="data:image/png;base64,${label.qrBase64}" alt="${escapeHtml(label.uniqueChildPartId)}" />`
        : `<div class="sticker-qr-right"></div>`;

      return `
        <div class="sticker-100x20">
          <div class="sticker-left">
            ${showHeader ? `<div class="sticker-company">${escapeHtml(label.companyName || DEFAULT_STICKER_COMPANY)}</div>` : ''}
            <div class="sticker-grid">
              <div class="sticker-line"><span>PANEL:</span> ${escapeHtml(label.panelNumber)} &nbsp;|&nbsp; <span>COMP:</span> ${escapeHtml(label.componentId)}</div>
              <div class="sticker-line">${escapeHtml(label.description)}</div>
              <div class="sticker-line"><span>QTY:</span> ${escapeHtml(String(label.quantity))} ${escapeHtml(label.unit)} &nbsp;|&nbsp; <span>UID:</span> <strong>${escapeHtml(label.uniqueChildPartId)}</strong></div>
            </div>
          </div>
          ${qrTag}
        </div>`;
    })
    .join('\n');

  const pageCss =
    mode === 'thermal'
      ? `
        @page { size: ${widthMm}mm ${heightMm}mm; margin: 0mm; }
        html, body { width: ${widthMm}mm; margin: 0; padding: 0; background: #fff; -webkit-print-color-adjust: exact; print-color-adjust: exact; }
        .sticker-sheet { display: flex; flex-direction: column; width: ${widthMm}mm; margin: 0; padding: 0; }
        .sticker-100x20 {
          width: ${widthMm}mm;
          height: ${Math.max(10, Number(heightMm) - 0.5)}mm;
          border: none;
          transform: translate(${offsetX}mm, ${offsetY}mm);
          page-break-inside: avoid;
          break-inside: avoid;
        }
        .sticker-100x20:not(:last-child) {
          page-break-after: always;
          break-after: page;
        }
        .sticker-100x20:last-child {
          page-break-after: auto;
          break-after: auto;
        }`
      : `
        @page { size: A4 portrait; margin: 6mm; }
        html, body { width: 210mm; margin: 0; padding: 6mm; background: #fff; -webkit-print-color-adjust: exact; print-color-adjust: exact; }
        .sticker-sheet {
          display: flex;
          flex-direction: column;
          align-items: flex-start;
          gap: 2.2mm;
        }
        .sticker-100x20 {
          width: ${widthMm}mm;
          height: ${heightMm}mm;
          border: 0.3mm solid #334155;
          border-radius: 1mm;
          transform: translate(${offsetX}mm, ${offsetY}mm);
          page-break-inside: avoid;
          break-inside: avoid;
        }`;

  const html = `<!DOCTYPE html>
<html>
<head>
  <meta charset="utf-8" />
  <title>Child Part QR Stickers (${widthMm}x${heightMm}mm)</title>
  <style>
    * { box-sizing: border-box; }
    ${pageCss}
    .sticker-100x20 {
      padding: 1.1mm 2.4mm;
      display: flex;
      align-items: center;
      justify-content: space-between;
      gap: 2mm;
      background: #ffffff;
      color: #000000;
      font-family: Arial, "Segoe UI", Roboto, sans-serif;
      overflow: hidden;
    }
    .sticker-left {
      flex: 1;
      min-width: 0;
      display: flex;
      flex-direction: column;
      justify-content: center;
    }
    .sticker-company {
      font-size: 7.5pt;
      font-weight: 800;
      line-height: 1.1;
      border-bottom: 0.25mm solid #0f172a;
      padding-bottom: 0.5mm;
      margin-bottom: 0.7mm;
      white-space: nowrap;
      overflow: hidden;
      text-overflow: ellipsis;
    }
    .sticker-grid {
      display: flex;
      flex-direction: column;
      gap: 0.45mm;
      font-size: 6.4pt;
      font-weight: 600;
      line-height: 1.2;
    }
    .sticker-grid span { font-weight: 800; }
    .sticker-line {
      white-space: nowrap;
      overflow: hidden;
      text-overflow: ellipsis;
    }
    .sticker-qr-right {
      width: 16.5mm;
      height: 16.5mm;
      flex-shrink: 0;
      object-fit: contain;
      image-rendering: pixelated;
      image-rendering: crisp-edges;
    }
  </style>
</head>
<body>
  <div class="sticker-sheet">${stickerHtml}</div>
</body>
</html>`;

  const iframe = document.createElement('iframe');
  iframe.style.position = 'fixed';
  iframe.style.right = '0';
  iframe.style.bottom = '0';
  iframe.style.width = '0';
  iframe.style.height = '0';
  iframe.style.border = '0';
  document.body.appendChild(iframe);

  const doc = iframe.contentWindow?.document;
  if (!doc || !iframe.contentWindow) {
    document.body.removeChild(iframe);
    return;
  }

  doc.open();
  doc.write(html);
  doc.close();

  const imgs = Array.from(doc.images);
  await Promise.all(
    imgs.map((img) =>
      img.complete
        ? Promise.resolve()
        : new Promise<void>((res) => {
            img.onload = () => res();
            img.onerror = () => res();
          })
    )
  );
  await new Promise((r) => setTimeout(r, 50));

  const cleanup = () => {
    setTimeout(() => {
      if (iframe.parentNode) {
        iframe.parentNode.removeChild(iframe);
      }
    }, 500);
  };

  iframe.contentWindow.onafterprint = cleanup;
  iframe.contentWindow.focus();
  iframe.contentWindow.print();
  setTimeout(cleanup, 60000);
}

/**
 * Prints the Final Product QR label in 100mm x 20mm Zebra ZD230 thermal sticker layout
 * containing Product #, Panel #, QA Checker, Child Parts count, and Final QR.
 */
export async function printFinalProductSticker(
  product: FinishedProduct,
  config?: Partial<PrinterConfiguration> | 'sheet' | 'thermal'
): Promise<void> {
  const count = product.componentCount || product.genealogyLinks?.length || 0;
  await printStickerLabels(
    [
      {
        id: `fp-${product.productUid}`,
        companyName: `${DEFAULT_STICKER_COMPANY} — FINAL PRODUCT`,
        panelNumber: product.panelNumber,
        componentId: product.qaInspector ? `QA: ${product.qaInspector}` : 'QA APPROVED',
        description: `PROD #: ${product.productUid}`,
        quantity: count,
        unit: 'PARTS',
        uniqueChildPartId: product.mainQrId,
        qrBase64: product.mainQrBase64,
      },
    ],
    config
  );
}

export const ComponentStickerLabel: React.FC<{
  label: StickerLabelData;
  showCompanyHeader?: boolean;
}> = ({ label, showCompanyHeader = true }) => {
  return (
    <div
      title="100 mm x 20 mm Physical Child Part QR Sticker"
      style={{
        width: '100mm',
        height: '20mm',
        border: '1px solid #334155',
        borderRadius: 4,
        background: '#ffffff',
        color: '#000000',
        padding: '1.2mm 2.4mm',
        display: 'flex',
        alignItems: 'center',
        justifyContent: 'space-between',
        gap: '2mm',
        overflow: 'hidden',
        boxSizing: 'border-box',
      }}
    >
      <div style={{ flex: 1, minWidth: 0, display: 'flex', flexDirection: 'column', justifyContent: 'center' }}>
        {showCompanyHeader && (
          <div
            style={{
              fontSize: '7.5pt',
              fontWeight: 800,
              lineHeight: 1.1,
              borderBottom: '1px solid #0f172a',
              paddingBottom: 2,
              marginBottom: 3,
              whiteSpace: 'nowrap',
              overflow: 'hidden',
              textOverflow: 'ellipsis',
            }}
          >
            {label.companyName || DEFAULT_STICKER_COMPANY}
          </div>
        )}
        <div style={{ fontSize: '6.5pt', fontWeight: 600, lineHeight: 1.25 }}>
          <div style={{ whiteSpace: 'nowrap', overflow: 'hidden', textOverflow: 'ellipsis' }}>
            <strong>PANEL:</strong> {label.panelNumber} | <strong>COMP:</strong> {label.componentId}
          </div>
          <div style={{ whiteSpace: 'nowrap', overflow: 'hidden', textOverflow: 'ellipsis' }}>
            {label.description}
          </div>
          <div style={{ whiteSpace: 'nowrap', overflow: 'hidden', textOverflow: 'ellipsis' }}>
            <strong>QTY:</strong> {label.quantity} {label.unit} | <strong>UID:</strong> <strong>{label.uniqueChildPartId}</strong>
          </div>
        </div>
      </div>
      {label.qrBase64 ? (
        <img
          src={`data:image/png;base64,${label.qrBase64}`}
          alt={label.uniqueChildPartId}
          style={{ width: '16.5mm', height: '16.5mm', flexShrink: 0, imageRendering: 'pixelated' }}
        />
      ) : (
        <div style={{ width: '16.5mm', height: '16.5mm', background: '#f1f5f9', flexShrink: 0 }} />
      )}
    </div>
  );
};
