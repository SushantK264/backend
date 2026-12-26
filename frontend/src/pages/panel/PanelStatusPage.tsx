import React, { useRef, useState } from 'react';
import {
  AlertCircle,
  ArrowLeft,
  CheckCircle2,
  Clock,
  Download,
  FileCheck2,
  FileText,
  RefreshCw,
  Search,
  Truck,
  Wrench,
  X,
} from 'lucide-react';
import { ApiClientError, productionApi, traceabilityApi } from '../../api/client';
import type { FinishedProduct, ProductionOrder } from '../../types';
import { formatLifecycleStatus, formatPlantDateTime } from '../../utils/format';
import { useBarcodeScanner } from '../../utils/useBarcodeScanner';

interface StageSummary {
  stepIndex: number; // 0: BOM Request, 1: Store, 2: Production Assembly, 3: Quality, 4: Final
  headline: string;
  detail: string;
  badgeClass: string;
  rejected?: boolean;
}

const PIPELINE_STEPS = [
  'BOM Request',
  'Store Material Issue',
  'Production Assembly',
  'Quality Inspection',
  'Final Approved',
];

export function formatProductionAssemblers(fp: FinishedProduct): string {
  const map = new Map<string, Set<string>>();
  for (const link of fp.genealogyLinks || []) {
    const op = (link.scannedBy || '').trim();
    if (!op) continue;
    const st = (link.stationName || 'General').trim();
    if (!map.has(op)) map.set(op, new Set<string>());
    map.get(op)!.add(st);
  }
  if (map.size === 0) return fp.productionOperator || '-';
  return Array.from(map.entries())
    .map(([op, stations]) => `${op} (${Array.from(stations).join(', ')})`)
    .join(' • ');
}

function describeOrderStage(order: ProductionOrder, finalProduct: FinishedProduct | null): StageSummary {
  if (finalProduct) {
    const delivered = finalProduct.deliveryStatus === 'DELIVERED';
    return {
      stepIndex: 4,
      headline: delivered ? 'Final Approved & Delivered' : 'Final Approved — QR Generated',
      detail: delivered
        ? `Quality Approved (${finalProduct.qaInspector || 'QA'}) and delivered to ${finalProduct.customerName || 'Customer'}.`
        : `Quality Approved (${finalProduct.qaInspector || 'QA'}) with Product # ${finalProduct.productUid}.`,
      badgeClass: 'badge badge-success',
    };
  }

  const st = (order.status || '').toUpperCase();
  const doneParts = (order.lines || []).filter((l) => l.assigned).length;
  const totalParts = (order.lines || []).length;

  if (st === 'BOM_UPLOADED' || st === 'DRAFT') {
    return {
      stepIndex: 0,
      headline: 'In Production — Request Created (Pending Send to Store)',
      detail: `BOM uploaded under Request ${order.orderNumber}. Not yet submitted to Store.`,
      badgeClass: 'badge badge-info',
    };
  }
  if (st === 'WAITING_FOR_STORE' || st === 'STORE_PENDING' || st === 'MATERIAL_PICKING') {
    return {
      stepIndex: 1,
      headline: 'In Store — Waiting for Material Issue',
      detail: `Request ${order.orderNumber} is currently with Store for material picking & verification.`,
      badgeClass: 'badge badge-warning',
    };
  }
  if (st === 'MATERIAL_ISSUED' || st === 'MATERIAL_RECEIVED') {
    return {
      stepIndex: 2,
      headline: 'In Production — Material Issued (Ready for Assembly)',
      detail: `Store issued all materials (${doneParts}/${totalParts} parts scanned in Assembly so far).`,
      badgeClass: 'badge badge-info',
    };
  }
  if (st === 'IN_PRODUCTION' || st === 'IN_PROGRESS' || st === 'ASSEMBLY_IN_PROGRESS' || st === 'RELEASED') {
    return {
      stepIndex: 2,
      headline: `In Production Assembly — ${doneParts} / ${totalParts} Parts Completed`,
      detail: `Operators are currently assembling child parts across Production stations.`,
      badgeClass: 'badge badge-info',
    };
  }
  if (st === 'REWORK') {
    return {
      stepIndex: 2,
      headline: 'In Production — Rework Required',
      detail: `Panel returned to Production Assembly for rework (${doneParts}/${totalParts} parts assigned).`,
      badgeClass: 'badge badge-danger',
      rejected: true,
    };
  }
  if (st === 'WAITING_FOR_QUALITY' || st === 'INSPECTION_IN_PROGRESS' || st === 'QA_PENDING') {
    return {
      stepIndex: 3,
      headline:
        st === 'INSPECTION_IN_PROGRESS'
          ? 'In Quality (QA) — Inspection In Progress'
          : 'In Quality (QA) — Waiting for Inspection',
      detail: `Production assembly completed (${totalParts}/${totalParts} parts) and submitted to Quality for Final Inspection.`,
      badgeClass: 'badge badge-warning',
    };
  }
  if (st === 'REJECTED' || st === 'QA_FAIL' || st === 'HOLD') {
    return {
      stepIndex: 3,
      headline: 'In Quality (QA) — Inspection Failed / On Hold',
      detail: `Quality logged a failure or hold during inspection. Not approved for Final QR.`,
      badgeClass: 'badge badge-danger',
      rejected: true,
    };
  }
  if (st === 'APPROVED' || st === 'QA_PASS' || st === 'RELEASED_TO_FINAL') {
    return {
      stepIndex: 4,
      headline: 'Quality Approved — Finalizing Record',
      detail: `Quality approved Panel ${order.panelNumber}.`,
      badgeClass: 'badge badge-success',
    };
  }

  return {
    stepIndex: 0,
    headline: formatLifecycleStatus(order.status).label,
    detail: `Current status: ${order.status}`,
    badgeClass: formatLifecycleStatus(order.status).badgeClass,
  };
}

export const PanelStatusPage: React.FC = () => {
  const [query, setQuery] = useState('');
  const [searchedQuery, setSearchedQuery] = useState('');
  const [loading, setLoading] = useState(false);
  const [downloadingPdf, setDownloadingPdf] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [matchedOrders, setMatchedOrders] = useState<ProductionOrder[]>([]);
  const [selectedOrder, setSelectedOrder] = useState<ProductionOrder | null>(null);
  const [finalProduct, setFinalProduct] = useState<FinishedProduct | null>(null);
  const [partFilter, setPartFilter] = useState('');
  const [stationFilter, setStationFilter] = useState('ALL');
  const searchInputRef = useRef<HTMLInputElement | null>(null);

  const handleCloseResult = () => {
    setSelectedOrder(null);
    setFinalProduct(null);
    setMatchedOrders([]);
    setSearchedQuery('');
    setQuery('');
    setPartFilter('');
    setStationFilter('ALL');
    setError(null);
    requestAnimationFrame(() => searchInputRef.current?.focus());
  };

  const selectOrderAndSyncFinal = (order: ProductionOrder | null, finalList: FinishedProduct[]) => {
    setSelectedOrder(order);
    setPartFilter('');
    setStationFilter('ALL');
    if (!order && finalList.length === 0) {
      setFinalProduct(null);
      return;
    }
    const matchedFinal = order
      ? finalList.find((fp) => fp.productionOrderId === order.id) || null
      : finalList[0] || null;
    setFinalProduct(matchedFinal);
  };

  const handleSearchValue = async (raw: string) => {
    const q = raw.trim();
    if (!q) return;
    setLoading(true);
    setError(null);
    setSearchedQuery(q);

    try {
      const isQrOrUrl = /^https?:\/\//i.test(q) || q.includes('/') || /UT-FP-[A-Z0-9]+/i.test(q);
      const [exactOrders, finalByPanel] = isQrOrUrl
        ? [[] as ProductionOrder[], [] as FinishedProduct[]]
        : await Promise.all([
            productionApi.getOrders(undefined, q).catch(() => [] as ProductionOrder[]),
            traceabilityApi.getByPanel(q).catch(() => [] as FinishedProduct[]),
          ]);

      let orders = exactOrders;
      let finals = finalByPanel;

      if (orders.length === 0 && finals.length === 0) {
        const smartFinal = await traceabilityApi.lookupSmart(q).catch(() => null);
        if (smartFinal) {
          finals = [smartFinal];
          orders = await productionApi.getOrders(undefined, smartFinal.panelNumber).catch(() => [] as ProductionOrder[]);
        } else {
          const allOrders = await productionApi.getOrders().catch(() => [] as ProductionOrder[]);
          const qLow = q.toLowerCase();
          orders = allOrders.filter(
            (o) =>
              o.panelNumber.toLowerCase() === qLow ||
              o.orderNumber.toLowerCase() === qLow
          );
        }
      }

      setMatchedOrders(orders);
      if (orders.length === 0 && finals.length === 0) {
        setSelectedOrder(null);
        setFinalProduct(null);
        setError(`No panel found matching "${q}". Check the Panel Number and try again.`);
        return;
      }

      const primaryOrder = orders.length > 0 ? orders[0] : null;
      selectOrderAndSyncFinal(primaryOrder, finals);
    } catch (err) {
      setError(err instanceof ApiClientError ? err.message : 'Failed to look up panel status');
    } finally {
      setLoading(false);
    }
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    await handleSearchValue(query);
  };

  useBarcodeScanner({
    enabled: !loading,
    onScan: (code) => {
      setQuery(code);
      handleSearchValue(code);
    },
  });

  const handleDownloadPdf = async () => {
    if (!finalProduct || downloadingPdf) return;
    setDownloadingPdf(true);
    setError(null);
    try {
      const blob = await traceabilityApi.downloadPdf(finalProduct.productUid);
      const url = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = `Traceability-${finalProduct.productUid}.pdf`;
      document.body.appendChild(a);
      a.click();
      document.body.removeChild(a);
      URL.revokeObjectURL(url);
    } catch (err) {
      setError(err instanceof ApiClientError ? err.message : 'Failed to download PDF');
    } finally {
      setDownloadingPdf(false);
    }
  };

  const stageSummary: StageSummary | null = selectedOrder
    ? describeOrderStage(selectedOrder, finalProduct)
    : finalProduct
      ? {
          stepIndex: 4,
          headline: finalProduct.deliveryStatus === 'DELIVERED' ? 'Final Approved & Delivered' : 'Final Approved — QR Generated',
          detail: `Product # ${finalProduct.productUid} is finalized.`,
          badgeClass: 'badge badge-success',
        }
      : null;

  const hasResult = Boolean(stageSummary && (selectedOrder || finalProduct));

  const stationOptions = finalProduct
    ? Array.from(new Set((finalProduct.genealogyLinks || []).map((g) => g.stationName || 'General')))
    : [];

  const filteredLinks = finalProduct
    ? (finalProduct.genealogyLinks || []).filter((g) => {
        if (stationFilter !== 'ALL' && (g.stationName || 'General') !== stationFilter) return false;
        const f = partFilter.trim().toLowerCase();
        return (
          !f ||
          g.qrCodeId.toLowerCase().includes(f) ||
          g.componentNumber.toLowerCase().includes(f) ||
          g.componentDescription.toLowerCase().includes(f) ||
          (g.scannedBy || '').toLowerCase().includes(f) ||
          (g.stationName || '').toLowerCase().includes(f)
        );
      })
    : [];

  const replacementByLinkId: Record<number, NonNullable<FinishedProduct['replacements']>> = {};
  if (finalProduct?.replacements) {
    for (const r of finalProduct.replacements) {
      if (!replacementByLinkId[r.genealogyLinkId]) {
        replacementByLinkId[r.genealogyLinkId] = [];
      }
      replacementByLinkId[r.genealogyLinkId].push(r);
    }
  }

  return (
    <div>
      <div className="card">
        <div className="card-header">
          <div>
            <h3 className="card-title">
              <FileText size={16} style={{ marginRight: 6, verticalAlign: 'middle' }} />
              Panel Traceability
            </h3>
            <div style={{ fontSize: 12.5, color: '#64748b', marginTop: 2 }}>
              Search a Panel Number to check its live factory stage or view its complete child parts traceability &amp; PDF once Quality Approved.
            </div>
          </div>
          {hasResult && (
            <div className="btn-row">
              <button
                type="button"
                className="btn btn-secondary btn-sm"
                disabled={loading}
                onClick={() => handleSearchValue(searchedQuery)}
              >
                <RefreshCw size={14} /> Refresh
              </button>
              <button
                type="button"
                className="btn btn-secondary btn-sm"
                onClick={handleCloseResult}
              >
                <X size={14} /> Close
              </button>
            </div>
          )}
        </div>

        <form onSubmit={handleSubmit} className="btn-row">
          <input
            ref={searchInputRef}
            type="text"
            autoFocus
            className="scan-input"
            style={{ flex: 1, minWidth: 260 }}
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            onKeyDown={(e) => {
              if (e.key === 'Tab' && query.trim().length >= 1) {
                e.preventDefault();
                handleSearchValue(query);
              }
            }}
            placeholder="Enter Panel Number (e.g. 100 or PNL-001)..."
          />
          <button type="submit" className="btn btn-primary" disabled={loading || !query.trim()}>
            <Search size={15} /> {loading ? 'Searching...' : 'Search Panel'}
          </button>
        </form>
      </div>

      {error && (
        <div className="alert alert-danger">
          <AlertCircle size={16} />
          <span>{error}</span>
        </div>
      )}

      {matchedOrders.length > 1 && (
        <div className="card" style={{ padding: '12px 16px' }}>
          <div style={{ fontSize: 12.5, fontWeight: 600, color: '#475569', marginBottom: 8 }}>
            Multiple Requests matched Panel <span className="mono">{searchedQuery}</span> — choose record:
          </div>
          <div className="btn-row">
            {matchedOrders.map((ord) => (
              <button
                key={ord.id}
                type="button"
                className={`btn btn-sm ${selectedOrder?.id === ord.id ? 'btn-primary' : 'btn-secondary'}`}
                onClick={async () => {
                  const finals = await traceabilityApi.getByPanel(ord.panelNumber).catch(() => [] as FinishedProduct[]);
                  selectOrderAndSyncFinal(ord, finals);
                }}
              >
                <span className="mono">{ord.orderNumber}</span> ({formatLifecycleStatus(ord.status).label})
              </button>
            ))}
          </div>
        </div>
      )}

      {hasResult && stageSummary && (
        <div
          className="card"
          style={{
            borderLeft: `4px solid ${finalProduct ? '#16a34a' : stageSummary.rejected ? '#dc2626' : '#0284c7'}`,
          }}
        >
          <div className="card-header">
            <div>
              <div style={{ display: 'flex', alignItems: 'center', gap: 10, flexWrap: 'wrap' }}>
                <h3 className="card-title" style={{ margin: 0 }}>
                  Panel <span className="mono">{finalProduct?.panelNumber || selectedOrder?.panelNumber}</span>
                </h3>
                <span className={stageSummary.badgeClass}>{stageSummary.headline}</span>
              </div>
              <div style={{ fontSize: 13, color: '#475569', marginTop: 4 }}>{stageSummary.detail}</div>
            </div>
            <button type="button" className="btn btn-secondary btn-sm" onClick={handleCloseResult}>
              <ArrowLeft size={14} /> Back
            </button>
          </div>

          <div
            style={{
              display: 'grid',
              gridTemplateColumns: 'repeat(auto-fit, minmax(145px, 1fr))',
              gap: 8,
              marginBottom: 14,
            }}
          >
            {PIPELINE_STEPS.map((label, idx) => {
              const isCompleted = finalProduct ? idx <= 4 : idx < stageSummary.stepIndex;
              const isCurrent = !finalProduct && idx === stageSummary.stepIndex;
              return (
                <div
                  key={label}
                  style={{
                    padding: '9px 11px',
                    borderRadius: 8,
                    border: `1px solid ${
                      isCompleted
                        ? '#86efac'
                        : isCurrent
                          ? stageSummary.rejected
                            ? '#fca5a5'
                            : '#7dd3fc'
                          : '#e2e8f0'
                    }`,
                    background: isCompleted
                      ? '#f0fdf4'
                      : isCurrent
                        ? stageSummary.rejected
                          ? '#fef2f2'
                          : '#f0f9ff'
                        : '#f8fafc',
                    display: 'flex',
                    alignItems: 'center',
                    gap: 8,
                    fontSize: 12.5,
                    fontWeight: isCompleted || isCurrent ? 600 : 500,
                    color: isCompleted ? '#166534' : isCurrent ? (stageSummary.rejected ? '#991b1b' : '#0369a1') : '#64748b',
                  }}
                >
                  {isCompleted ? <CheckCircle2 size={14} /> : <Clock size={14} />}
                  <span>{label}</span>
                </div>
              );
            })}
          </div>

          <div className="table-wrap">
            <table>
              <tbody>
                <tr>
                  <th>Panel #</th>
                  <td className="mono"><strong>{finalProduct?.panelNumber || selectedOrder?.panelNumber}</strong></td>
                  <th>Request ID</th>
                  <td className="mono">{finalProduct?.productionOrderNumber || selectedOrder?.orderNumber || '-'}</td>
                  <th>BOM #</th>
                  <td className="mono">{finalProduct?.bomNumber || selectedOrder?.bomNumber || '-'}</td>
                </tr>
                {!finalProduct && selectedOrder && (
                  <tr>
                    <th>Current Stage</th>
                    <td>
                      {stageSummary.stepIndex === 0 && 'Production (BOM Uploaded)'}
                      {stageSummary.stepIndex === 1 && 'Store (Material Picking / Issue)'}
                      {stageSummary.stepIndex === 2 && 'Production (Assembly Stations)'}
                      {stageSummary.stepIndex === 3 && 'Quality (QA Inspection)'}
                    </td>
                    <th>Parts Scanned</th>
                    <td>
                      <strong>{(selectedOrder.lines || []).filter((l) => l.assigned).length}</strong> /{' '}
                      <strong>{(selectedOrder.lines || []).length}</strong>
                    </td>
                    <th>Last Updated</th>
                    <td>
                      {formatPlantDateTime(
                        selectedOrder.completedAt ||
                          selectedOrder.materialReceivedAt ||
                          selectedOrder.storeCompletedAt ||
                          selectedOrder.createdAt
                      )}
                    </td>
                  </tr>
                )}
                {finalProduct && (
                  <tr>
                    <th>Product # (Serial)</th>
                    <td className="mono"><strong>{finalProduct.productUid}</strong></td>
                    <th>Final QR ID</th>
                    <td className="mono"><strong>{finalProduct.mainQrId}</strong></td>
                    <th>QA Checked By</th>
                    <td><strong>{finalProduct.qaInspector || '-'}</strong> ({formatPlantDateTime(finalProduct.qaInspectedAt)})</td>
                  </tr>
                )}
              </tbody>
            </table>
          </div>

          {!finalProduct && (
            <div className="alert alert-info" style={{ marginTop: 12, marginBottom: 0 }}>
              <Clock size={15} style={{ flexShrink: 0 }} />
              <span>
                Child parts traceability &amp; PDF download will be available automatically after Quality approves this panel.
              </span>
            </div>
          )}
        </div>
      )}

      {finalProduct && (
        <div className="card">
          <div className="card-header">
            <div>
              <h3 className="card-title">
                <FileCheck2 size={16} style={{ marginRight: 6, verticalAlign: 'middle' }} />
                Child Parts Traceability — <span className="mono">{finalProduct.productUid}</span>
              </h3>
              <div style={{ fontSize: 12.5, color: '#64748b' }}>
                Showing <strong>{filteredLinks.length}</strong> of <strong>{finalProduct.genealogyLinks?.length || 0}</strong> child part(s)
                with station, assembly operator, Store &amp; Quality history.
              </div>
            </div>
            <button type="button" className="btn btn-primary" disabled={downloadingPdf} onClick={handleDownloadPdf}>
              <Download size={15} /> {downloadingPdf ? 'Downloading...' : 'Download PDF'}
            </button>
          </div>

          <div className="table-wrap" style={{ marginBottom: 14 }}>
            <table>
              <tbody>
                <tr>
                  <th>Store Issued By</th>
                  <td>{finalProduct.storeIssuedBy || '-'} ({formatPlantDateTime(finalProduct.storeIssuedAt)})</td>
                  <th>Production Assembled By</th>
                  <td><strong>{formatProductionAssemblers(finalProduct)}</strong></td>
                </tr>
                <tr>
                  <th>Quality Approved By</th>
                  <td>
                    <span className="badge badge-success">Approved</span>{' '}
                    <strong>{finalProduct.qaInspector || '-'}</strong> ({finalProduct.latestInspectionNumber || '-'})
                  </td>
                  <th>Delivery Status</th>
                  <td>
                    {finalProduct.deliveryStatus === 'DELIVERED' ? (
                      <span className="badge badge-success">
                        <Truck size={12} style={{ marginRight: 4, verticalAlign: 'middle' }} />
                        Delivered to {finalProduct.customerName || '-'} ({formatPlantDateTime(finalProduct.deliveryDate)})
                      </span>
                    ) : (
                      <span className="badge badge-neutral">Approved — Not Delivered Yet</span>
                    )}
                  </td>
                </tr>
              </tbody>
            </table>
          </div>

          <div className="filter-bar">
            <input
              type="text"
              className="filter-input"
              value={partFilter}
              onChange={(e) => setPartFilter(e.target.value)}
              placeholder="Search Child Part QR ID, Component ID, Description, Station, or Operator..."
            />
            {stationOptions.length > 0 && (
              <select
                className="filter-select"
                value={stationFilter}
                onChange={(e) => setStationFilter(e.target.value)}
              >
                <option value="ALL">All Stations ({finalProduct.genealogyLinks?.length || 0})</option>
                {stationOptions.map((st) => (
                  <option key={st} value={st}>{st}</option>
                ))}
              </select>
            )}
          </div>

          <div className="table-wrap">
            <table>
              <thead>
                <tr>
                  <th>Child Part QR ID</th>
                  <th>Component ID</th>
                  <th>Description</th>
                  <th>Qty</th>
                  <th>Station</th>
                  <th>Assembled By</th>
                  <th>Scan Time</th>
                  <th>Quality Verified By</th>
                  <th>Status</th>
                </tr>
              </thead>
              <tbody>
                {filteredLinks.map((g) => {
                  const repls = replacementByLinkId[g.id] || [];
                  return (
                    <tr key={g.id} style={{ background: g.lifecycleStatus === 'REPLACED' ? '#fffbeb' : undefined }}>
                      <td className="mono"><strong>{g.qrCodeId}</strong></td>
                      <td className="mono">{g.componentNumber}</td>
                      <td>{g.componentDescription}</td>
                      <td style={{ whiteSpace: 'nowrap' }}><strong>{g.assignedQty} {g.unit}</strong></td>
                      <td><span className="badge badge-info">{g.stationName || 'General'}</span></td>
                      <td style={{ fontSize: 12, whiteSpace: 'nowrap' }}>
                        <strong>{g.scannedBy || '-'}</strong> ({g.consumptionMethod === 'MANUAL_ENTRY' ? 'Manual' : 'QR Scan'})
                      </td>
                      <td style={{ fontSize: 12, whiteSpace: 'nowrap' }}>{formatPlantDateTime(g.scannedAt)}</td>
                      <td style={{ fontSize: 12, whiteSpace: 'nowrap' }}>
                        <span className="badge badge-success">Verified</span>{' '}
                        <strong>{finalProduct.qaInspector || '-'}</strong>
                      </td>
                      <td>
                        {g.lifecycleStatus === 'REPLACED' ? (
                          <div>
                            <span className="badge badge-warning">Replaced</span>
                            {repls.map((r) => (
                              <div key={r.id} style={{ fontSize: 11.5, marginTop: 2 }}>
                                → <span className="mono"><strong>{r.replacementChildPartId}</strong></span>
                              </div>
                            ))}
                          </div>
                        ) : (
                          <span className="badge badge-success">Active</span>
                        )}
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>

          {finalProduct.replacements && finalProduct.replacements.length > 0 && (
            <div style={{ marginTop: 18 }}>
              <h4 style={{ margin: '0 0 8px', fontSize: 14.5 }}>
                <Wrench size={14} style={{ marginRight: 6, verticalAlign: 'middle' }} />
                After-Delivery Replacements ({finalProduct.replacements.length})
              </h4>
              <div className="table-wrap">
                <table>
                  <thead>
                    <tr>
                      <th>Original Part QR</th>
                      <th>Replacement Part QR</th>
                      <th>Date</th>
                      <th>Reason</th>
                      <th>Replaced By</th>
                      <th>Service Ref</th>
                    </tr>
                  </thead>
                  <tbody>
                    {finalProduct.replacements.map((r) => (
                      <tr key={r.id} style={{ background: '#fffbeb' }}>
                        <td className="mono">{r.originalChildPartId}</td>
                        <td className="mono"><strong>{r.replacementChildPartId}</strong></td>
                        <td style={{ fontSize: 12 }}>{formatPlantDateTime(r.replacementDate)}</td>
                        <td>{r.replacementReason}</td>
                        <td>{r.replacedBy}</td>
                        <td className="mono">{r.serviceReference}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </div>
          )}
        </div>
      )}
    </div>
  );
};
