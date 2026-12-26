import React, { useEffect, useRef, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import * as XLSX from 'xlsx';
import {
  AlertCircle,
  CheckCircle2,
  Clock,
  Lock,
  QrCode,
  Send,
  Trash2,
  Upload,
} from 'lucide-react';
import { ApiClientError, masterApi, productionApi } from '../../api/client';
import { ROUTES } from '../../config/routes';
import type { ProductionOrder } from '../../types';
import {
  type BomValidationErrorRow,
  DeleteOrderModal,
  DRAFT_REQUEST_STATUSES,
  executeDirectStickerPrint,
  stickerCountForLine,
  supportsDuplicateQr,
  totalStickersForOrder,
  WAITING_STORE_STATUSES,
} from './productionShared';

function extractExcelPanelNumber(buffer: ArrayBuffer): string | null {
  try {
    const wb = XLSX.read(buffer, { type: 'array' });
    const firstSheet = wb.SheetNames[0];
    if (!firstSheet) return null;
    const rows = XLSX.utils.sheet_to_json<unknown[]>(wb.Sheets[firstSheet], { header: 1, blankrows: false });
    for (let i = 0; i < Math.min(rows.length, 10); i++) {
      const hdr = (rows[i] || []).map((c) => String(c || '').trim().toLowerCase().replace(/[^a-z0-9]/g, ''));
      const panelCol = hdr.findIndex((h) => h === 'panelnumber' || h === 'panelno' || h === 'panel' || h === 'productpanelnumber');
      if (panelCol >= 0) {
        for (let r = i + 1; r < rows.length; r++) {
          const val = String((rows[r] || [])[panelCol] || '').trim();
          if (val) return val;
        }
        return null;
      }
    }
  } catch {
    // Ignore non-xlsx / malformed files; backend handles invalid file format errors
  }
  return null;
}

export const UploadBomPage: React.FC = () => {
  const navigate = useNavigate();
  const bomFileInputRef = useRef<HTMLInputElement | null>(null);
  const [panelNumber, setPanelNumber] = useState('');
  const [file, setFile] = useState<File | null>(null);
  const [existingPanels, setExistingPanels] = useState<Set<string>>(new Set());
  const [panelError, setPanelError] = useState<string | null>(null);
  const [excelPanelHint, setExcelPanelHint] = useState<string | null>(null);
  const [excelRowErrors, setExcelRowErrors] = useState<BomValidationErrorRow[]>([]);
  const [draftOrder, setDraftOrder] = useState<ProductionOrder | null>(null);
  const [showDraftReview, setShowDraftReview] = useState(false);
  const [waitingStoreOrder, setWaitingStoreOrder] = useState<ProductionOrder | null>(null);
  const [qrModeBusyComp, setQrModeBusyComp] = useState<string | null>(null);
  const [deleteTarget, setDeleteTarget] = useState<ProductionOrder | null>(null);
  const [banner, setBanner] = useState<{ ok: boolean; text: string } | null>(null);
  const [busy, setBusy] = useState(false);

  const loadActiveState = async () => {
    try {
      const [orders, boms] = await Promise.all([
        productionApi.getOrders(),
        masterApi.getBoms().catch(() => []),
      ]);
      const draft = orders.find((o) => DRAFT_REQUEST_STATUSES.has(o.status)) || null;
      const atStore = orders.find((o) => WAITING_STORE_STATUSES.has(o.status)) || null;
      setDraftOrder(draft);
      setWaitingStoreOrder(atStore);

      const used = new Set<string>();
      for (const o of orders) {
        if (o.panelNumber?.trim()) used.add(o.panelNumber.trim().toLowerCase());
      }
      for (const b of boms) {
        if (b.panelNumber?.trim()) used.add(b.panelNumber.trim().toLowerCase());
      }
      setExistingPanels(used);
    } catch {
      // Backend enforces locks on submit
    }
  };

  useEffect(() => {
    loadActiveState();
  }, []);

  useEffect(() => {
    const typed = panelNumber.trim();
    if (typed) {
      if (existingPanels.has(typed.toLowerCase())) {
        setPanelError(`Panel Number "${typed}" already exists. Enter a unique Panel Number.`);
      } else {
        setPanelError(null);
      }
      return;
    }
    if (excelPanelHint && existingPanels.has(excelPanelHint.toLowerCase())) {
      setPanelError(`Panel Number "${excelPanelHint}" in Excel already exists. Enter a unique Panel Number above.`);
    } else {
      setPanelError(null);
    }
  }, [existingPanels, panelNumber, excelPanelHint]);

  const handlePanelNumberChange = (val: string) => {
    setPanelNumber(val);
    setBanner(null);
  };

  const handleFileChange = async (selectedFile: File | null) => {
    setFile(selectedFile);
    setExcelRowErrors([]);
    setBanner(null);
    if (!selectedFile) {
      setExcelPanelHint(null);
      return;
    }
    if (!selectedFile.name.toLowerCase().endsWith('.xlsx')) {
      setExcelPanelHint(null);
      setBanner({ ok: false, text: 'Please select a valid .xlsx Excel file.' });
      return;
    }
    const buf = await selectedFile.arrayBuffer();
    const detected = extractExcelPanelNumber(buf);
    setExcelPanelHint(detected);
  };

  const handleSubmitBom = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!file || busy || draftOrder || waitingStoreOrder || panelError) return;
    setBanner(null);
    setExcelRowErrors([]);
    setBusy(true);
    try {
      const fd = new FormData();
      if (panelNumber.trim()) fd.append('panelNumber', panelNumber.trim());
      fd.append('file', file);

      const createdBom = await masterApi.uploadBom(fd);
      const createdOrder = await productionApi.createOrder({
        bomId: createdBom.id,
        panelNumber: createdBom.panelNumber,
        plannedQty: 1,
        autoRequest: true,
      });

      setFile(null);
      setExcelPanelHint(null);
      if (bomFileInputRef.current) bomFileInputRef.current.value = '';
      setPanelNumber('');
      setPanelError(null);
      setDraftOrder(createdOrder);
      setShowDraftReview(true);
      setExistingPanels((prev) => new Set([...prev, createdOrder.panelNumber.trim().toLowerCase()]));
      setBanner({
        ok: true,
        text: `BOM uploaded for Panel ${createdOrder.panelNumber}. Review child parts below and send to Store.`,
      });
    } catch (err) {
      if (err instanceof ApiClientError) {
        if (err.code === 'DUPLICATE_PANEL') {
          setPanelError(err.message);
          loadActiveState();
        } else {
          const rawErrors = err.details?.rowErrors;
          if (Array.isArray(rawErrors) && rawErrors.length > 0 && rawErrors.some((r) => (r as BomValidationErrorRow).rowNumber)) {
            setExcelRowErrors(rawErrors as BomValidationErrorRow[]);
          } else {
            setBanner({ ok: false, text: err.message });
          }
          loadActiveState();
        }
      } else {
        setBanner({ ok: false, text: 'BOM upload failed. Please try again.' });
      }
    } finally {
      setBusy(false);
    }
  };

  const handleToggleDuplicateQr = async (
    order: ProductionOrder,
    componentNumber: string,
    duplicateToQty: boolean
  ) => {
    if (qrModeBusyComp || busy) return;
    const prevOrder = draftOrder;
    setDraftOrder({
      ...order,
      lines: order.lines.map((l) =>
        l.componentNumber.trim().toUpperCase() === componentNumber.trim().toUpperCase()
          ? { ...l, batchQr: duplicateToQty }
          : l
      ),
    });
    setQrModeBusyComp(componentNumber);
    setBanner(null);
    try {
      const updated = await productionApi.configureQrModes(order.id, [
        { componentNumber, batchQr: duplicateToQty },
      ]);
      setDraftOrder(updated);
    } catch (err) {
      if (prevOrder) setDraftOrder(prevOrder);
      setBanner({ ok: false, text: err instanceof ApiClientError ? err.message : 'Unable to update QR option.' });
    } finally {
      setQrModeBusyComp(null);
    }
  };

  const handleSendToStoreAndPrint = async () => {
    if (!draftOrder || busy) return;
    setBanner(null);
    setBusy(true);
    try {
      const updated = await productionApi.sendToStore(
        draftOrder.id,
        `Material request for Panel ${draftOrder.panelNumber}`
      );
      const freshBom = await masterApi.getBomById(updated.bomId);
      setDraftOrder(null);
      setShowDraftReview(false);
      setWaitingStoreOrder(updated);
      const printRes = await executeDirectStickerPrint(freshBom, updated.orderNumber);
      setBanner({
        ok: true,
        text: `Request ${updated.orderNumber} sent to Store. ${printRes.message}`,
      });
    } catch (err) {
      setBanner({ ok: false, text: err instanceof ApiClientError ? err.message : 'Unable to send request to Store.' });
      await loadActiveState();
    } finally {
      setBusy(false);
    }
  };

  const handleConfirmDeleteDraft = async () => {
    if (!deleteTarget || busy) return;
    setBusy(true);
    setBanner(null);
    try {
      await productionApi.deleteOrder(deleteTarget.id);
      const reqNo = deleteTarget.orderNumber;
      setDeleteTarget(null);
      setShowDraftReview(false);
      await loadActiveState();
      setBanner({ ok: true, text: `Deleted Request ${reqNo}. You can upload a new BOM now.` });
    } catch (err) {
      setBanner({ ok: false, text: err instanceof ApiClientError ? err.message : 'Cannot delete right now.' });
    } finally {
      setBusy(false);
    }
  };

  const storeLocked = Boolean(waitingStoreOrder && !(draftOrder && showDraftReview));
  const draftPendingReview = Boolean(draftOrder && !showDraftReview);
  const uploadDisabled = storeLocked || draftPendingReview || busy;

  return (
    <div>
      {banner && (
        <div className={`alert ${banner.ok ? 'alert-success' : 'alert-danger'}`}>
          {banner.ok ? <CheckCircle2 size={16} /> : <AlertCircle size={16} />}
          <span>{banner.text}</span>
        </div>
      )}

      {draftPendingReview && draftOrder && (
        <div className="alert alert-warning" style={{ justifyContent: 'space-between', flexWrap: 'wrap', gap: 10 }}>
          <div style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
            <Clock size={16} style={{ flexShrink: 0 }} />
            <span>
              <strong>Pending Draft BOM:</strong> Request{' '}
              <strong className="mono">{draftOrder.orderNumber}</strong> (Panel{' '}
              <strong className="mono">{draftOrder.panelNumber}</strong>) has not been sent to Store yet.
            </span>
          </div>
          <div className="btn-row">
            <button
              type="button"
              className="btn btn-primary btn-sm"
              onClick={() => setShowDraftReview(true)}
            >
              <QrCode size={14} /> Open Request
            </button>
            <button
              type="button"
              className="btn btn-danger btn-sm"
              onClick={() => setDeleteTarget(draftOrder)}
            >
              <Trash2 size={14} /> Delete Draft
            </button>
          </div>
        </div>
      )}

      {storeLocked && waitingStoreOrder && (
        <div className="alert alert-warning" style={{ justifyContent: 'space-between', flexWrap: 'wrap', gap: 10 }}>
          <div style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
            <Lock size={16} style={{ flexShrink: 0 }} />
            <span>
              <strong>Store Request Active:</strong> Store currently holds Request{' '}
              <strong className="mono">{waitingStoreOrder.orderNumber}</strong> (Panel{' '}
              <strong className="mono">{waitingStoreOrder.panelNumber}</strong>). Upload is disabled until Store issues material back to Production.
            </span>
          </div>
          <button
            type="button"
            className="btn btn-secondary btn-sm"
            onClick={() => navigate(ROUTES.productionWaitingStore)}
          >
            <Clock size={14} /> Waiting for Store
          </button>
        </div>
      )}

      {!(draftOrder && showDraftReview) && (
        <div className="card" style={storeLocked || draftPendingReview ? { opacity: 0.58 } : undefined}>
          <div className="card-header">
            <h3 className="card-title">
              <Upload size={16} style={{ marginRight: 6, verticalAlign: 'middle' }} />
              Upload BOM (.xlsx)
            </h3>
          </div>
          <form onSubmit={handleSubmitBom}>
            <div className="form-grid" style={{ gridTemplateColumns: 'repeat(auto-fit, minmax(260px, 1fr))' }}>
              <div className="field">
                <label>Panel Number</label>
                <input
                  value={panelNumber}
                  onChange={(e) => handlePanelNumberChange(e.target.value)}
                  disabled={uploadDisabled}
                  placeholder="Enter unique Panel Number (or read from Excel)"
                  style={panelError ? { borderColor: '#dc2626', boxShadow: '0 0 0 3px rgba(220, 38, 38, 0.12)' } : undefined}
                />
                {panelError && (
                  <div style={{ fontSize: 12.5, color: '#dc2626', fontWeight: 600, marginTop: 3 }}>
                    {panelError}
                  </div>
                )}
              </div>
              <div className="field">
                <label>BOM Excel File (.xlsx) *</label>
                <input
                  ref={bomFileInputRef}
                  type="file"
                  accept=".xlsx"
                  required
                  disabled={uploadDisabled}
                  onChange={(e) => handleFileChange(e.target.files?.[0] || null)}
                />
              </div>
            </div>
            <div className="btn-row" style={{ marginTop: 14 }}>
              <button
                type="submit"
                className="btn btn-primary"
                disabled={uploadDisabled || !file || Boolean(panelError)}
              >
                <Upload size={15} /> {busy ? 'Submitting...' : 'Submit BOM'}
              </button>
            </div>
          </form>
        </div>
      )}

      {excelRowErrors.length > 0 && (
        <div className="card" style={{ borderLeft: '4px solid #dc2626' }}>
          <h3 className="card-title" style={{ color: '#b91c1c', marginBottom: 10 }}>
            Please fix these Excel rows ({excelRowErrors.length})
          </h3>
          <div className="table-wrap">
            <table>
              <thead>
                <tr>
                  <th style={{ width: 80 }}>Row</th>
                  <th>Issue</th>
                </tr>
              </thead>
              <tbody>
                {excelRowErrors.map((err, i) => (
                  <tr key={i} style={{ background: '#fef2f2' }}>
                    <td>{err.rowNumber || '-'}</td>
                    <td style={{ color: '#991b1b' }}>{err.message}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {draftOrder && showDraftReview && (
        <div className="card">
          <div className="card-header">
            <div>
              <h3 className="card-title">
                <QrCode size={16} style={{ marginRight: 6, verticalAlign: 'middle' }} />
                Material Request <span className="mono">{draftOrder.orderNumber}</span> — Panel{' '}
                <span className="mono">{draftOrder.panelNumber}</span>
              </h3>
              <div style={{ fontSize: 12.5, color: '#64748b', marginTop: 2 }}>
                BOM <strong className="mono">{draftOrder.bomNumber}</strong> •{' '}
                <strong>{draftOrder.lines.length}</strong> Child Parts •{' '}
                <strong>{totalStickersForOrder(draftOrder)}</strong> QR Stickers to Print
              </div>
            </div>
            <div className="btn-row">
              <button
                type="button"
                className="btn btn-secondary btn-sm"
                disabled={busy}
                onClick={() => setShowDraftReview(false)}
              >
                Back to Upload
              </button>
              <button
                type="button"
                className="btn btn-danger btn-sm"
                disabled={busy}
                onClick={() => setDeleteTarget(draftOrder)}
              >
                <Trash2 size={14} /> Delete BOM
              </button>
            </div>
          </div>

          <div className="table-wrap" style={{ marginBottom: 16 }}>
            <table>
              <thead>
                <tr>
                  <th>Item #</th>
                  <th>Component ID</th>
                  <th>Description</th>
                  <th>Qty</th>
                  <th style={{ width: 110 }}>Duplicate QR</th>
                  <th>QR Code</th>
                </tr>
              </thead>
              <tbody>
                {draftOrder.lines.map((line) => {
                  const isToggling = qrModeBusyComp === line.componentNumber;
                  const copies = stickerCountForLine(line);
                  const canDuplicate = supportsDuplicateQr(line.requiredQty, line.unit);
                  return (
                    <tr key={line.id} style={{ background: canDuplicate && line.batchQr ? '#f0f9ff' : undefined }}>
                      <td className="mono">{line.itemNumber}</td>
                      <td className="mono" style={{ whiteSpace: 'nowrap' }}><strong>{line.componentNumber}</strong></td>
                      <td>{line.description}</td>
                      <td style={{ whiteSpace: 'nowrap' }}><strong>{line.requiredQty} {line.unit}</strong></td>
                      <td>
                        {canDuplicate ? (
                          <label style={{ display: 'inline-flex', alignItems: 'center', gap: 6, cursor: 'pointer', fontSize: 12.5 }}>
                            <input
                              type="checkbox"
                              checked={Boolean(line.batchQr)}
                              disabled={isToggling || busy}
                              onChange={(e) =>
                                handleToggleDuplicateQr(draftOrder, line.componentNumber, e.target.checked)
                              }
                              style={{ width: 17, height: 17, cursor: 'pointer', accentColor: '#0284c7' }}
                            />
                            <span>{isToggling ? 'Saving...' : `× ${line.requiredQty}`}</span>
                          </label>
                        ) : (
                          <span style={{ color: '#cbd5e1' }}>—</span>
                        )}
                      </td>
                      <td style={{ whiteSpace: 'nowrap' }}>
                        <span className="mono"><strong>{line.qrCodeId}</strong></span>
                        {canDuplicate && line.batchQr && copies > 1 ? (
                          <span className="badge badge-info" style={{ marginLeft: 6 }}>{copies} copies</span>
                        ) : null}
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>

          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: 12 }}>
            <div style={{ fontSize: 13, color: '#475569' }}>
              Review child parts &amp; QR count, then click to send to Store and print <strong>{totalStickersForOrder(draftOrder)}</strong> sticker(s).
            </div>
            <button
              type="button"
              className="btn btn-primary"
              disabled={busy || Boolean(qrModeBusyComp)}
              onClick={handleSendToStoreAndPrint}
            >
              <Send size={15} /> Send Request &amp; Print Stickers ({totalStickersForOrder(draftOrder)})
            </button>
          </div>
        </div>
      )}

      <DeleteOrderModal
        order={deleteTarget}
        busy={busy}
        onCancel={() => setDeleteTarget(null)}
        onConfirm={handleConfirmDeleteDraft}
      />
    </div>
  );
};
