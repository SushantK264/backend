import React, { useEffect, useState } from 'react';
import {
  AlertCircle,
  CheckCircle2,
  ClipboardCheck,
  Printer,
  RefreshCw,
  XCircle,
} from 'lucide-react';
import { ApiClientError, productionApi, qaApi, traceabilityApi } from '../../api/client';
import { executeFinalProductStickerPrint } from '../production/productionShared';
import type { FinishedProduct, ProductionOrder, QaInspection, QaInspectionItem } from '../../types';
import { formatLifecycleStatus, formatPlantDateTime } from '../../utils/format';
import { useBarcodeScanner } from '../../utils/useBarcodeScanner';

const QA_QUEUE_STATUSES = new Set([
  'WAITING_FOR_QUALITY',
  'INSPECTION_IN_PROGRESS',
  'QA_PENDING',
  'REJECTED',
  'QA_FAIL',
]);

export const InspectionsPage: React.FC = () => {
  const [orders, setOrders] = useState<ProductionOrder[]>([]);
  const [inspections, setInspections] = useState<QaInspection[]>([]);
  const [selectedOrder, setSelectedOrder] = useState<ProductionOrder | null>(null);
  const [activeInspection, setActiveInspection] = useState<QaInspection | null>(null);
  const [overallRemarks, setOverallRemarks] = useState('');
  const [failingItem, setFailingItem] = useState<QaInspectionItem | null>(null);
  const [itemFailReason, setItemFailReason] = useState('');
  const [rejectModalOpen, setRejectModalOpen] = useState(false);
  const [rejectReason, setRejectReason] = useState('');
  const [rejectDisposition, setRejectDisposition] = useState<'REWORK' | 'HOLD' | 'SCRAP'>('REWORK');
  const [generatedFinal, setGeneratedFinal] = useState<FinishedProduct | null>(null);

  const [queueSearch, setQueueSearch] = useState('');
  const [statusFilter, setStatusFilter] = useState<'ALL' | 'WAITING_FOR_QUALITY' | 'INSPECTION_IN_PROGRESS' | 'APPROVED' | 'REJECTED'>('ALL');
  const [fromDate, setFromDate] = useState('');
  const [toDate, setToDate] = useState('');
  const [modalSearch, setModalSearch] = useState('');
  const [banner, setBanner] = useState<{ ok: boolean; text: string } | null>(null);
  const [busy, setBusy] = useState(false);

  const loadData = async () => {
    try {
      const [allOrders, allInsp] = await Promise.all([
        productionApi.getOrders(),
        qaApi.getInspections(),
      ]);
      setOrders(allOrders);
      setInspections(allInsp);
    } catch (err) {
      setBanner({ ok: false, text: err instanceof ApiClientError ? err.message : 'Failed to load Quality queue' });
    }
  };

  const formatStationSummary = (o: ProductionOrder) => {
    const byStation = new Map<string, number>();
    for (const l of o.lines) {
      if (l.stationName) {
        byStation.set(l.stationName, (byStation.get(l.stationName) || 0) + 1);
      }
    }
    if (byStation.size === 0) return `${o.lines.length} parts`;
    return Array.from(byStation.entries()).map(([k, v]) => `${k}: ${v}`).join(' | ');
  };

  useEffect(() => {
    loadData();
  }, []);

  const handleOpenInspection = async (order: ProductionOrder) => {
    setBusy(true);
    setBanner(null);
    setFailingItem(null);
    setItemFailReason('');
    setRejectModalOpen(false);
    setRejectReason('');
    setModalSearch('');
    try {
      const started = await qaApi.startOrResumeInspection(order.id);
      setSelectedOrder(order);
      setActiveInspection(started);
      setOverallRemarks(started.remarks || '');
      await loadData();
    } catch (err) {
      setBanner({ ok: false, text: err instanceof ApiClientError ? err.message : 'Failed to start inspection' });
    } finally {
      setBusy(false);
    }
  };

  const handleToggleVerifyItem = async (item: QaInspectionItem) => {
    if (!activeInspection || !item.id || busy) return;
    const isVerified = item.result === 'VERIFIED' || item.result === 'PASS';
    setBusy(true);
    try {
      const updated = await qaApi.updateInspectionItem(
        activeInspection.id,
        item.id,
        isVerified ? 'PENDING' : 'VERIFIED'
      );
      setActiveInspection(updated);
    } catch (err) {
      setBanner({ ok: false, text: err instanceof ApiClientError ? err.message : 'Failed to update check' });
    } finally {
      setBusy(false);
    }
  };

  const handleScannerVerifyItem = async (scannedCode: string) => {
    if (!activeInspection || busy) return;
    const code = scannedCode.trim();
    const match = (activeInspection.items || []).find(
      (i) => (i.qrCodeId || i.measuredValue || '').trim().toUpperCase() === code.toUpperCase()
    );
    if (!match || !match.id) {
      setBanner({ ok: false, text: `Scanned QR "${code}" not found in Inspection ${activeInspection.inspectionNumber}.` });
      return;
    }
    if (match.result === 'VERIFIED' || match.result === 'PASS') {
      setBanner({ ok: true, text: `Already verified ${match.qrCodeId || match.checkCode} (${match.componentNumber || ''}).` });
      return;
    }
    setBusy(true);
    try {
      const updated = await qaApi.updateInspectionItem(activeInspection.id, match.id, 'VERIFIED');
      setActiveInspection(updated);
      setBanner({ ok: true, text: `Scanner verified ${match.qrCodeId || match.checkCode} (${match.componentNumber || ''}).` });
    } catch (err) {
      setBanner({ ok: false, text: err instanceof ApiClientError ? err.message : 'Scanner verification failed' });
    } finally {
      setBusy(false);
    }
  };

  useBarcodeScanner({
    enabled: Boolean(selectedOrder && activeInspection && !failingItem && !rejectModalOpen && !generatedFinal),
    onScan: handleScannerVerifyItem,
  });

  const handlePrintFinalSticker = async () => {
    if (!generatedFinal) return;
    try {
      const res = await executeFinalProductStickerPrint(generatedFinal);
      setBanner({ ok: true, text: res.message });
    } catch (err) {
      setBanner({ ok: false, text: err instanceof ApiClientError ? err.message : 'Failed to print Final Product sticker' });
    }
  };

  const handleConfirmFailItem = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!activeInspection || !failingItem?.id || !itemFailReason.trim() || busy) return;
    setBusy(true);
    try {
      const updated = await qaApi.updateInspectionItem(
        activeInspection.id,
        failingItem.id,
        'FAILED',
        itemFailReason.trim()
      );
      setActiveInspection(updated);
      setFailingItem(null);
      setItemFailReason('');
    } catch (err) {
      setBanner({ ok: false, text: err instanceof ApiClientError ? err.message : 'Failed to mark part failed' });
    } finally {
      setBusy(false);
    }
  };

  const handleVerifyAll = async () => {
    if (!activeInspection || busy) return;
    setBusy(true);
    try {
      const updated = await qaApi.verifyAllItems(activeInspection.id, true);
      setActiveInspection(updated);
    } catch (err) {
      setBanner({ ok: false, text: err instanceof ApiClientError ? err.message : 'Failed to verify all parts' });
    } finally {
      setBusy(false);
    }
  };

  const handleSubmitFinalApproval = async () => {
    if (!selectedOrder || !activeInspection || busy) return;
    setBusy(true);
    setBanner(null);
    try {
      await qaApi.submitFinalApproval(activeInspection.id, overallRemarks.trim());
      const finalProduct = await traceabilityApi.createFinishedProduct(selectedOrder.id);
      setSelectedOrder(null);
      setActiveInspection(null);
      setGeneratedFinal(finalProduct);
      setBanner({
        ok: true,
        text: `Approved! Generated Serial Number ${finalProduct.productUid} & Final QR ${finalProduct.mainQrId}.`,
      });
      await loadData();
    } catch (err) {
      setBanner({ ok: false, text: err instanceof ApiClientError ? err.message : 'Final approval failed' });
    } finally {
      setBusy(false);
    }
  };

  const handleSubmitRejection = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!selectedOrder || !activeInspection || busy) return;
    setBusy(true);
    setBanner(null);
    try {
      await qaApi.submitRejection(activeInspection.id, {
        defectCode: 'QUALITY_CHECK_FAIL',
        reason: rejectReason.trim(),
        severity: 'MAJOR',
        disposition: rejectDisposition,
      });
      const reqNo = selectedOrder.orderNumber;
      setRejectModalOpen(false);
      setSelectedOrder(null);
      setActiveInspection(null);
      setBanner({
        ok: false,
        text: `Request ${reqNo} marked REJECTED (${rejectDisposition}). Final Product QR generation blocked.`,
      });
      await loadData();
    } catch (err) {
      setBanner({ ok: false, text: err instanceof ApiClientError ? err.message : 'Rejection failed' });
    } finally {
      setBusy(false);
    }
  };

  const items = activeInspection?.items || [];
  const verifiedCount = items.filter((i) => i.result === 'VERIFIED' || i.result === 'PASS').length;
  const failedCount = items.filter((i) => i.result === 'FAILED' || i.result === 'FAIL').length;
  const allVerified = items.length > 0 && verifiedCount === items.length && failedCount === 0;

  const filteredModalItems = items.filter((i) => {
    const q = modalSearch.trim().toLowerCase();
    return (
      !q ||
      (i.qrCodeId || '').toLowerCase().includes(q) ||
      (i.componentNumber || '').toLowerCase().includes(q) ||
      (i.checkName || '').toLowerCase().includes(q) ||
      (i.stationName || '').toLowerCase().includes(q)
    );
  });

  const queueOrders = orders.filter((o) => {
    if (!QA_QUEUE_STATUSES.has(o.status)) return false;

    const q = queueSearch.trim().toLowerCase();
    const matchesSearch =
      !q ||
      o.orderNumber.toLowerCase().includes(q) ||
      o.panelNumber.toLowerCase().includes(q) ||
      o.bomNumber.toLowerCase().includes(q) ||
      (o.completedBy || o.assignedOperator || '').toLowerCase().includes(q);
    if (!matchesSearch) return false;

    if (statusFilter === 'WAITING_FOR_QUALITY' && !['WAITING_FOR_QUALITY', 'QA_PENDING'].includes(o.status)) return false;
    if (statusFilter === 'INSPECTION_IN_PROGRESS' && o.status !== 'INSPECTION_IN_PROGRESS') return false;
    if (statusFilter === 'APPROVED' && !['APPROVED', 'QA_PASS', 'RELEASED_TO_FINAL'].includes(o.status)) return false;
    if (statusFilter === 'REJECTED' && !['REJECTED', 'QA_FAIL', 'HOLD'].includes(o.status)) return false;

    const cmpDate = (o.completedAt || o.createdAt || '').slice(0, 10);
    if (fromDate && cmpDate < fromDate) return false;
    if (toDate && cmpDate > toDate) return false;
    return true;
  });

  return (
    <div>
      {banner && (
        <div className={`alert ${banner.ok ? 'alert-success' : 'alert-danger'} no-print`}>
          {banner.ok ? <CheckCircle2 size={16} /> : <AlertCircle size={16} />}
          <span>{banner.text}</span>
        </div>
      )}

      <div className="card no-print">
        <div className="card-header">
          <h3 className="card-title">
            <ClipboardCheck size={16} style={{ marginRight: 6, verticalAlign: 'middle' }} />
            Quality Inspections ({queueOrders.length})
          </h3>
          <div className="btn-row">
            <button type="button" className="btn btn-secondary btn-sm" onClick={loadData}>
              <RefreshCw size={14} /> Refresh
            </button>
          </div>
        </div>

        <div className="filter-bar">
          <input
            type="text"
            className="filter-input"
            value={queueSearch}
            onChange={(e) => setQueueSearch(e.target.value)}
            placeholder="Filter by Panel #, Request ID, BOM #, or Operator..."
          />
          <select
            className="filter-select"
            value={statusFilter}
            onChange={(e) =>
              setStatusFilter(
                e.target.value as 'ALL' | 'WAITING_FOR_QUALITY' | 'INSPECTION_IN_PROGRESS' | 'APPROVED' | 'REJECTED'
              )
            }
          >
            <option value="ALL">All Inspection Statuses</option>
            <option value="WAITING_FOR_QUALITY">Waiting for Quality</option>
            <option value="INSPECTION_IN_PROGRESS">Inspection In Progress</option>
            <option value="REJECTED">Rejected</option>
          </select>
          <input
            type="date"
            className="filter-select"
            value={fromDate}
            onChange={(e) => setFromDate(e.target.value)}
          />
          <input
            type="date"
            className="filter-select"
            value={toDate}
            onChange={(e) => setToDate(e.target.value)}
          />
        </div>

        {queueOrders.length === 0 ? (
          <div style={{ fontSize: 14, color: '#64748b', padding: '12px 0' }}>
            No matching panels in this Quality view.
          </div>
        ) : (
          <div className="table-wrap">
            <table>
              <thead>
                <tr>
                  <th>Panel #</th>
                  <th>Request ID</th>
                  <th>Total Child Parts</th>
                  <th>Station Completion & Operators</th>
                  <th>Submitted By</th>
                  <th>Production Completion Date</th>
                  <th>Inspection Status</th>
                  <th>Action</th>
                </tr>
              </thead>
              <tbody>
                {queueOrders.map((o) => {
                  const st = formatLifecycleStatus(o.status);
                  const canInspect = QA_QUEUE_STATUSES.has(o.status);
                  return (
                    <tr
                      key={o.id}
                      className={canInspect ? 'row-clickable' : undefined}
                      onClick={() => canInspect && handleOpenInspection(o)}
                    >
                      <td className="mono"><strong>{o.panelNumber}</strong></td>
                      <td className="mono"><strong>{o.orderNumber}</strong></td>
                      <td><strong>{o.lines.length}</strong> parts</td>
                      <td style={{ fontSize: 12, maxWidth: 260 }}>{formatStationSummary(o)}</td>
                      <td>{o.completedBy || o.assignedOperator || '-'}</td>
                      <td style={{ fontSize: 12.5 }}>{formatPlantDateTime(o.completedAt)}</td>
                      <td><span className={st.badgeClass}>{st.label}</span></td>
                      <td>
                        {canInspect ? (
                          <button
                            type="button"
                            className="btn btn-primary btn-sm"
                            onClick={(e) => {
                              e.stopPropagation();
                              handleOpenInspection(o);
                            }}
                          >
                            {o.status === 'INSPECTION_IN_PROGRESS' ? 'Resume Inspection' : 'Start Inspection'}
                          </button>
                        ) : (
                          <span className="badge badge-neutral">Finalized ({inspections.filter((i) => i.productionOrderId === o.id).length} attempt)</span>
                        )}
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        )}
      </div>

      {selectedOrder && activeInspection && (
        <div className="modal-backdrop">
          <div className="modal-card wide" style={{ maxWidth: 1080 }}>
            <div className="modal-header">
              <div>
                <h3 className="card-title">
                  Quality Inspection <span className="mono">{activeInspection.inspectionNumber}</span> — Panel{' '}
                  <span className="mono">{selectedOrder.panelNumber}</span>
                </h3>
                <div style={{ fontSize: 12.5, color: '#64748b' }}>
                  Request <strong className="mono">{selectedOrder.orderNumber}</strong> | Verified:{' '}
                  <strong>{verifiedCount} / {items.length}</strong> | Failed:{' '}
                  <strong style={{ color: failedCount > 0 ? '#dc2626' : '#16a34a' }}>{failedCount}</strong>
                </div>
              </div>
              <div className="btn-row">
                <button
                  type="button"
                  className="btn btn-secondary btn-sm"
                  disabled={busy}
                  onClick={handleVerifyAll}
                >
                  Verify All Parts OK
                </button>
                <button
                  type="button"
                  className="btn btn-secondary btn-sm"
                  onClick={() => {
                    setSelectedOrder(null);
                    setActiveInspection(null);
                  }}
                >
                  Close
                </button>
              </div>
            </div>

            <div className="modal-body">
              {selectedOrder.stationStatuses && selectedOrder.stationStatuses.length > 0 && (
                <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap', marginBottom: 12 }}>
                  {selectedOrder.stationStatuses.map((ss) => (
                    <span key={ss.id} className="badge badge-success">
                      {ss.stationName} ({ss.completedBy || ss.assignedOperator || '-'}) — Station Completed
                    </span>
                  ))}
                </div>
              )}

              {failingItem && (
                <form
                  onSubmit={handleConfirmFailItem}
                  style={{
                    background: '#fef2f2',
                    border: '1px solid #ef4444',
                    borderRadius: 8,
                    padding: 12,
                    marginBottom: 12,
                  }}
                >
                  <div style={{ fontWeight: 700, fontSize: 13, color: '#b91c1c', marginBottom: 8 }}>
                    Mark Child Part FAILED: <span className="mono">{failingItem.qrCodeId || failingItem.checkCode}</span> ({failingItem.componentNumber})
                  </div>
                  <div className="btn-row">
                    <input
                      type="text"
                      required
                      className="filter-input"
                      value={itemFailReason}
                      onChange={(e) => setItemFailReason(e.target.value)}
                      placeholder="Enter mandatory defect / rejection reason..."
                    />
                    <button type="button" className="btn btn-secondary btn-sm" onClick={() => setFailingItem(null)}>
                      Cancel
                    </button>
                    <button type="submit" className="btn btn-danger btn-sm" disabled={busy}>
                      Confirm Fail
                    </button>
                  </div>
                </form>
              )}

              <div className="filter-bar">
                <input
                  type="text"
                  className="filter-input"
                  value={modalSearch}
                  onChange={(e) => setModalSearch(e.target.value)}
                  placeholder="Search Child Part Unique ID, Component ID, Description, or Station..."
                />
              </div>

              <div className="table-wrap">
                <table>
                  <thead>
                    <tr>
                      <th style={{ width: 62 }}>Verify</th>
                      <th>Component ID</th>
                      <th>Child Part Unique ID</th>
                      <th>Component Description</th>
                      <th>Station Name</th>
                      <th>Used By Operator</th>
                      <th>Scan Date & Time</th>
                      <th>Verification Status</th>
                      <th>Fail</th>
                    </tr>
                  </thead>
                  <tbody>
                    {filteredModalItems.map((item) => {
                      const isVerified = item.result === 'VERIFIED' || item.result === 'PASS';
                      const isFailed = item.result === 'FAILED' || item.result === 'FAIL';
                      return (
                        <tr
                          key={item.id || item.checkCode}
                          style={{ background: isFailed ? '#fef2f2' : isVerified ? '#edf7f3' : undefined }}
                        >
                          <td>
                            <input
                              type="checkbox"
                              checked={isVerified}
                              disabled={busy}
                              onChange={() => handleToggleVerifyItem(item)}
                              style={{ width: 18, height: 18, cursor: 'pointer', accentColor: '#2e7d67' }}
                            />
                          </td>
                          <td className="mono">{item.componentNumber || '-'}</td>
                          <td className="mono"><strong>{item.qrCodeId || item.measuredValue || '-'}</strong></td>
                          <td>{item.checkName}</td>
                          <td><span className="badge badge-info">{item.stationName || 'General'}</span></td>
                          <td>{item.usedByOperator || '-'}</td>
                          <td style={{ fontSize: 12 }}>{formatPlantDateTime(item.scannedAt)}</td>
                          <td>
                            {isVerified && <span className="badge badge-success">Verified</span>}
                            {isFailed && (
                              <div>
                                <span className="badge badge-danger">Failed</span>
                                {item.rejectionReason && (
                                  <div style={{ fontSize: 11.5, color: '#b91c1c', marginTop: 2 }}>{item.rejectionReason}</div>
                                )}
                              </div>
                            )}
                            {!isVerified && !isFailed && <span className="badge badge-warning">Pending Check</span>}
                          </td>
                          <td>
                            <button
                              type="button"
                              className="btn btn-danger btn-sm"
                              disabled={busy}
                              onClick={() => {
                                setFailingItem(item);
                                setItemFailReason(item.rejectionReason || '');
                              }}
                            >
                              <XCircle size={12} /> Fail
                            </button>
                          </td>
                        </tr>
                      );
                    })}
                  </tbody>
                </table>
              </div>

              <div className="field" style={{ marginTop: 14 }}>
                <label>Overall Quality Inspection Remarks</label>
                <input
                  value={overallRemarks}
                  onChange={(e) => setOverallRemarks(e.target.value)}
                  placeholder="Optional inspection notes..."
                />
              </div>

              {rejectModalOpen && (
                <form
                  onSubmit={handleSubmitRejection}
                  style={{ marginTop: 14, background: '#fef2f2', padding: 14, borderRadius: 8, border: '1px solid #fecaca' }}
                >
                  <div style={{ fontWeight: 700, fontSize: 13.5, color: '#991b1b', marginBottom: 8 }}>
                    Reject Panel
                  </div>
                  <div className="form-grid">
                    <div className="field">
                      <label>Rejection Reason *</label>
                      <input
                        required
                        value={rejectReason}
                        onChange={(e) => setRejectReason(e.target.value)}
                        placeholder="Describe failed parts or issue..."
                      />
                    </div>
                    <div className="field">
                      <label>Action</label>
                      <select
                        value={rejectDisposition}
                        onChange={(e) => setRejectDisposition(e.target.value as 'REWORK' | 'HOLD' | 'SCRAP')}
                      >
                        <option value="REWORK">Return to Production (Rework)</option>
                        <option value="HOLD">Hold</option>
                        <option value="SCRAP">Scrap</option>
                      </select>
                    </div>
                  </div>
                  <div className="btn-row" style={{ marginTop: 10 }}>
                    <button type="button" className="btn btn-secondary btn-sm" onClick={() => setRejectModalOpen(false)}>Cancel</button>
                    <button type="submit" className="btn btn-danger btn-sm" disabled={busy}>
                      Confirm Reject
                    </button>
                  </div>
                </form>
              )}
            </div>

            <div className="modal-footer">
              <div style={{ fontSize: 13, color: '#475569' }}>
                Verified <strong>{verifiedCount}</strong> / <strong>{items.length}</strong> | Failed: <strong>{failedCount}</strong>
              </div>
              <div className="btn-row">
                <button
                  type="button"
                  className="btn btn-danger"
                  disabled={busy}
                  onClick={() => setRejectModalOpen(true)}
                >
                  <XCircle size={15} /> Reject Product
                </button>
                <button
                  type="button"
                  className="btn btn-success"
                  disabled={!allVerified || busy}
                  onClick={handleSubmitFinalApproval}
                >
                  <CheckCircle2 size={15} /> SUBMIT FINAL APPROVAL
                </button>
              </div>
            </div>
          </div>
        </div>
      )}

      {generatedFinal && (
        <div className="modal-backdrop">
          <div className="modal-card" style={{ maxWidth: 560 }}>
            <div className="modal-header no-print">
              <h3 className="card-title">Final Product Approved — Serial Number & QR Issued</h3>
              <button type="button" className="btn btn-secondary btn-sm" onClick={() => setGeneratedFinal(null)}>Close</button>
            </div>
            <div className="modal-body" style={{ display: 'flex', gap: 20, alignItems: 'center', flexWrap: 'wrap' }}>
              {generatedFinal.mainQrBase64 && (
                <div className="qr-card" style={{ width: 210 }}>
                  <img src={`data:image/png;base64,${generatedFinal.mainQrBase64}`} alt={generatedFinal.mainQrId} style={{ width: 175, height: 175 }} />
                  <div style={{ fontSize: 11, fontWeight: 700, marginTop: 4 }}>FINAL PRODUCT QR</div>
                  <div className="mono" style={{ fontSize: 10.5, marginTop: 2 }}>{generatedFinal.mainQrId}</div>
                </div>
              )}
              <div style={{ flex: 1, minWidth: 230 }}>
                <div style={{ marginBottom: 8 }}>
                  <div style={{ fontSize: 11.5, color: '#64748b', fontWeight: 700 }}>FINAL PRODUCT SERIAL NUMBER</div>
                  <div className="mono" style={{ fontSize: 18, fontWeight: 800, color: '#0f1f33' }}>
                    {generatedFinal.productUid}
                  </div>
                </div>
                <div style={{ fontSize: 13.5, lineHeight: 1.7 }}>
                  <div><strong>Panel Number:</strong> <span className="mono">{generatedFinal.panelNumber}</span></div>
                  <div><strong>Request ID:</strong> <span className="mono">{generatedFinal.productionOrderNumber}</span></div>
                  <div><strong>BOM Number:</strong> <span className="mono">{generatedFinal.bomNumber}</span></div>
                  <div><strong>Child Parts Tracked:</strong> {generatedFinal.componentCount || generatedFinal.genealogyLinks?.length || 0}</div>
                  <div><strong>Quality Checked By:</strong> {generatedFinal.qaInspector || '-'}</div>
                  <div><strong>Approval Status:</strong> <span className="badge badge-success">Approved</span></div>
                  <div><strong>Approved At:</strong> {formatPlantDateTime(generatedFinal.createdAt)}</div>
                </div>
                <div style={{ fontSize: 11.5, color: '#475569', marginTop: 8 }}>
                  Scan Final QR to download PDF report directly (Product Header + Child Parts List), or search Product # above.
                </div>
              </div>
            </div>
            <div className="modal-footer no-print">
              <button type="button" className="btn btn-primary" onClick={handlePrintFinalSticker}>
                <Printer size={15} /> Print Final Product Label
              </button>
              <button type="button" className="btn btn-secondary" onClick={() => setGeneratedFinal(null)}>
                Done
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};
