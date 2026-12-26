import React, { useEffect, useRef, useState } from 'react';
import {
  AlertCircle,
  ArrowLeft,
  CheckCircle2,
  QrCode,
  RefreshCw,
  ScanLine,
} from 'lucide-react';
import { ApiClientError, productionApi } from '../../api/client';
import { useAuth } from '../../context/AuthContext';
import type { ProductionOrder, Station } from '../../types';
import { formatPlantDateTime } from '../../utils/format';
import { useBarcodeScanner } from '../../utils/useBarcodeScanner';
import { ASSEMBLY_STATUSES } from './productionShared';

export const AssemblyPage: React.FC = () => {
  const { session } = useAuth();
  const [orders, setOrders] = useState<ProductionOrder[]>([]);
  const [stations, setStations] = useState<Station[]>([]);
  const [panelFilter, setPanelFilter] = useState('');
  const [statusFilter, setStatusFilter] = useState<'ALL' | 'READY' | 'SCANNING' | 'REWORK'>('ALL');
  const [selectedOrder, setSelectedOrder] = useState<ProductionOrder | null>(null);
  const [activeStationId, setActiveStationId] = useState<number | ''>('');
  const [qrInput, setQrInput] = useState('');
  const [scanFeedback, setScanFeedback] = useState<{ ok: boolean; message: string; meta?: string } | null>(null);
  const [scanning, setScanning] = useState(false);
  const [banner, setBanner] = useState<{ ok: boolean; text: string } | null>(null);
  const [busy, setBusy] = useState(false);
  const scanInputRef = useRef<HTMLInputElement | null>(null);

  const loadData = async (keepAssemblyOrderId?: number) => {
    try {
      const [orderList, stationList] = await Promise.all([
        productionApi.getOrders(),
        productionApi.getStations(true),
      ]);
      setOrders(orderList);
      setStations(stationList);
      if (stationList.length > 0 && !activeStationId) {
        setActiveStationId(stationList[0].id);
      }
      if (keepAssemblyOrderId) {
        setSelectedOrder(orderList.find((o) => o.id === keepAssemblyOrderId) || null);
      }
    } catch (err) {
      setBanner({ ok: false, text: err instanceof ApiClientError ? err.message : 'Failed to load assembly queue' });
    }
  };

  useEffect(() => {
    loadData();
  }, []);

  useEffect(() => {
    if (selectedOrder?.id) {
      scanInputRef.current?.focus();
    }
  }, [selectedOrder?.id]);

  // Live multi-operator sync: when 2-3 Production users assemble the same panel concurrently,
  // keep Remaining/Used lists & station counts fresh so consumed parts vanish across all logins.
  useEffect(() => {
    if (!selectedOrder?.id) return;
    const orderId = selectedOrder.id;
    let cancelled = false;

    const syncActiveOrder = async () => {
      if (cancelled || scanning || busy) return;
      try {
        const fresh = await productionApi.getOrder(orderId);
        if (cancelled) return;
        if (!ASSEMBLY_STATUSES.has(fresh.status)) {
          setSelectedOrder(null);
          await loadData();
          setBanner({
            ok: true,
            text: `Panel ${fresh.panelNumber} (${fresh.orderNumber}) moved to ${fresh.status.replace(/_/g, ' ')}.`,
          });
          return;
        }
        setSelectedOrder(fresh);
        setOrders((prev) => prev.map((o) => (o.id === fresh.id ? fresh : o)));
      } catch {
        // silent retry on next interval
      }
    };

    const timer = window.setInterval(syncActiveOrder, 2500);
    const onFocusOrVisible = () => {
      if (document.visibilityState === 'visible') {
        syncActiveOrder();
      }
    };
    window.addEventListener('focus', onFocusOrVisible);
    document.addEventListener('visibilitychange', onFocusOrVisible);
    return () => {
      cancelled = true;
      window.clearInterval(timer);
      window.removeEventListener('focus', onFocusOrVisible);
      document.removeEventListener('visibilitychange', onFocusOrVisible);
    };
  }, [selectedOrder?.id, scanning, busy]);

  const activeStation = stations.find((s) => s.id === Number(activeStationId)) || stations[0] || null;

  const openStationContainer = (order: ProductionOrder) => {
    setSelectedOrder(order);
    setQrInput('');
    setScanFeedback(null);
    if (stations.length > 0 && !activeStationId) {
      setActiveStationId(stations[0].id);
    }
  };

  const consumePart = async (code: string, method: 'QR_SCAN' | 'MANUAL_ENTRY') => {
    if (!selectedOrder || scanning || !code.trim()) return;
    if (!activeStation) {
      setScanFeedback({ ok: false, message: 'No active station configured.' });
      return;
    }
    const prevOrder = selectedOrder;
    if (method === 'MANUAL_ENTRY') {
      setSelectedOrder({
        ...selectedOrder,
        lines: selectedOrder.lines.map((l) =>
          l.qrCodeId.toUpperCase() === code.trim().toUpperCase()
            ? {
                ...l,
                assigned: true,
                stationId: activeStation.id,
                stationName: activeStation.stationName,
                consumptionMethod: method,
              }
            : l
        ),
      });
    }
    setScanning(true);
    setScanFeedback(null);
    try {
      const asgn = await productionApi.scanComponent(selectedOrder.id, code.trim(), {
        stationId: activeStation.id,
        stationName: activeStation.stationName,
        method,
      });
      if (method === 'QR_SCAN') {
        setQrInput('');
      }
      await loadData(selectedOrder.id);
      setScanFeedback({
        ok: true,
        message: `[${activeStation.stationName}] Checked ${asgn.qrCodeId} (${asgn.componentNumber})`,
        meta: `${asgn.scannedBy} • ${formatPlantDateTime(asgn.scannedAt)}`,
      });
    } catch (err) {
      setSelectedOrder(prevOrder);
      await loadData(selectedOrder.id);
      setScanFeedback({
        ok: false,
        message: err instanceof ApiClientError ? err.message : 'Unable to record scan. Please try again.',
      });
    } finally {
      setScanning(false);
      if (method === 'QR_SCAN') {
        requestAnimationFrame(() => scanInputRef.current?.focus());
      }
    }
  };

  // Capture Zebra DS2278 USB/Bluetooth scanner input anywhere in Station Container
  useBarcodeScanner({
    enabled: Boolean(selectedOrder),
    onScan: (code) => consumePart(code, 'QR_SCAN'),
  });

  const handleUndoLine = async (lineId: number) => {
    if (!selectedOrder || scanning) return;
    setScanning(true);
    try {
      await productionApi.undoLineScan(selectedOrder.id, lineId);
      await loadData(selectedOrder.id);
      setScanFeedback({ ok: true, message: 'Restored part back to Remaining list.' });
    } catch (err) {
      setScanFeedback({ ok: false, message: err instanceof ApiClientError ? err.message : 'Undo failed' });
    } finally {
      setScanning(false);
    }
  };

  const handleFinalSubmitToQuality = async () => {
    if (!selectedOrder || busy) return;
    setBusy(true);
    setBanner(null);
    try {
      const updated = await productionApi.completeOrder(selectedOrder.id);
      setSelectedOrder(null);
      await loadData();
      setBanner({
        ok: true,
        text: `Panel ${updated.panelNumber} (${updated.orderNumber}) submitted to Quality.`,
      });
    } catch (err) {
      setScanFeedback({
        ok: false,
        message: err instanceof ApiClientError ? err.message : 'Submit to Quality blocked',
      });
    } finally {
      setBusy(false);
    }
  };

  const assemblyOrders = orders.filter((o) => {
    if (!ASSEMBLY_STATUSES.has(o.status)) return false;
    const q = panelFilter.trim().toLowerCase();
    const matches =
      !q ||
      o.panelNumber.toLowerCase().includes(q) ||
      o.bomNumber.toLowerCase().includes(q) ||
      o.orderNumber.toLowerCase().includes(q);
    if (!matches) return false;
    const scanned = o.lines.filter((l) => l.assigned).length;
    if (statusFilter === 'READY') return scanned === 0 && o.status !== 'REWORK' && o.status !== 'REJECTED' && o.status !== 'QA_FAIL';
    if (statusFilter === 'SCANNING') return scanned > 0 && o.status !== 'REWORK' && o.status !== 'REJECTED';
    if (statusFilter === 'REWORK') return ['REWORK', 'REJECTED', 'QA_FAIL'].includes(o.status);
    return true;
  });

  const orderLines = selectedOrder?.lines || [];
  const remainingLinesAll = orderLines.filter((l) => !l.assigned);
  const allUsedLines = orderLines.filter((l) => l.assigned);
  const stationUsedLines = activeStation
    ? allUsedLines.filter((l) => l.stationId === activeStation.id)
    : [];

  const overallTotal = orderLines.length;
  const overallScanned = allUsedLines.length;
  const overallPct = overallTotal > 0 ? Math.round((overallScanned * 100) / overallTotal) : 0;
  const allPartsCompleted = overallTotal > 0 && remainingLinesAll.length === 0;

  return (
    <div>
      {banner && (
        <div className={`alert ${banner.ok ? 'alert-success' : 'alert-danger'}`}>
          {banner.ok ? <CheckCircle2 size={16} /> : <AlertCircle size={16} />}
          <span>{banner.text}</span>
        </div>
      )}

      {!selectedOrder ? (
        <div className="card">
          <div className="card-header">
            <h3 className="card-title">
              <ScanLine size={16} style={{ marginRight: 6, verticalAlign: 'middle' }} />
              Assembly ({assemblyOrders.length})
            </h3>
            <button type="button" className="btn btn-secondary btn-sm" onClick={() => loadData()}>
              <RefreshCw size={14} /> Refresh
            </button>
          </div>

          <div className="filter-bar">
            <input
              type="text"
              className="filter-input"
              value={panelFilter}
              onChange={(e) => setPanelFilter(e.target.value)}
              placeholder="Search Request ID, Panel #, or BOM #..."
            />
            <select
              className="filter-select"
              value={statusFilter}
              onChange={(e) => setStatusFilter(e.target.value as 'ALL' | 'READY' | 'SCANNING' | 'REWORK')}
            >
              <option value="ALL">All Ready ({assemblyOrders.length})</option>
              <option value="READY">Ready for Assembly</option>
              <option value="SCANNING">Assembly In Progress</option>
              <option value="REWORK">QA Rework</option>
            </select>
          </div>

          {assemblyOrders.length === 0 ? (
            <div style={{ fontSize: 14, color: '#64748b', padding: '12px 0' }}>
              No panels issued from Store yet.
            </div>
          ) : (
            <div className="table-wrap">
              <table>
                <thead>
                  <tr>
                    <th>Request ID</th>
                    <th>Panel #</th>
                    <th>BOM #</th>
                    <th>Progress</th>
                    <th>Action</th>
                  </tr>
                </thead>
                <tbody>
                  {assemblyOrders.map((o) => {
                    const done = o.lines.filter((l) => l.assigned).length;
                    const tot = o.lines.length;
                    return (
                      <tr key={o.id} className="row-clickable" onClick={() => openStationContainer(o)}>
                        <td className="mono" style={{ whiteSpace: 'nowrap' }}><strong>{o.orderNumber}</strong></td>
                        <td className="mono" style={{ whiteSpace: 'nowrap' }}><strong>{o.panelNumber}</strong></td>
                        <td className="mono" style={{ whiteSpace: 'nowrap' }}>{o.bomNumber}</td>
                        <td style={{ whiteSpace: 'nowrap' }}><strong>{done} / {tot}</strong> checked</td>
                        <td style={{ whiteSpace: 'nowrap' }}>
                          <button
                            type="button"
                            className="btn btn-primary btn-sm"
                            onClick={(e) => {
                              e.stopPropagation();
                              openStationContainer(o);
                            }}
                          >
                            <ScanLine size={13} /> Open Assembly
                          </button>
                        </td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            </div>
          )}
        </div>
      ) : (
        <div className="card">
          <div className="card-header">
            <div>
              <h3 className="card-title" style={{ display: 'flex', alignItems: 'center', gap: 8, flexWrap: 'wrap' }}>
                <span>
                  Panel <span className="mono">{selectedOrder.panelNumber}</span> •{' '}
                  <span className="mono">{selectedOrder.orderNumber}</span>
                </span>
                <span className="badge badge-info" title="Syncs live across concurrent Production logins">
                  <span className="live-dot" /> Live Sync • {session?.username || 'Operator'}
                </span>
              </h3>
              <div style={{ fontSize: 12.5, color: '#64748b', marginTop: 2 }}>
                Completed: <strong>{overallScanned} / {overallTotal}</strong> ({overallPct}%) • Remaining: <strong>{remainingLinesAll.length}</strong>
              </div>
            </div>
            <div className="btn-row">
              <button type="button" className="btn btn-secondary btn-sm" onClick={() => setSelectedOrder(null)}>
                <ArrowLeft size={14} /> Back to List
              </button>
              <button
                type="button"
                className="btn btn-success btn-sm"
                disabled={!allPartsCompleted || busy}
                onClick={handleFinalSubmitToQuality}
              >
                <CheckCircle2 size={14} /> Submit to Quality
              </button>
            </div>
          </div>

          <div className="progress-track" style={{ marginBottom: 14 }}>
            <div className="progress-fill" style={{ width: `${overallPct}%` }} />
          </div>

          <div className="pill-toggle-group" style={{ marginBottom: 14 }}>
            {stations.map((st) => {
              const countAtStation = allUsedLines.filter((l) => l.stationId === st.id).length;
              return (
                <button
                  key={st.id}
                  type="button"
                  className={`pill-toggle-btn ${activeStation?.id === st.id ? 'active' : ''}`}
                  onClick={() => {
                    setActiveStationId(st.id);
                    setScanFeedback(null);
                    scanInputRef.current?.focus();
                  }}
                >
                  {st.stationName} ({countAtStation})
                </button>
              );
            })}
          </div>

          <form
            onSubmit={(e) => {
              e.preventDefault();
              consumePart(qrInput, 'QR_SCAN');
            }}
            style={{ background: '#f0f9ff', padding: 12, borderRadius: 8, border: '1px solid #bae6fd', marginBottom: 14 }}
          >
            <div style={{ fontSize: 12.5, fontWeight: 700, color: '#0369a1', marginBottom: 6 }}>
              <QrCode size={14} style={{ marginRight: 5, verticalAlign: 'middle' }} />
              Scan Child Part QR at {activeStation?.stationName || 'Station'}
            </div>
            <div className="btn-row">
              <input
                ref={scanInputRef}
                type="text"
                className="scan-input"
                style={{ flex: 1 }}
                value={qrInput}
                disabled={scanning || allPartsCompleted}
                onChange={(e) => setQrInput(e.target.value)}
                onKeyDown={(e) => {
                  if (e.key === 'Tab' && qrInput.trim().length >= 3) {
                    e.preventDefault();
                    consumePart(qrInput, 'QR_SCAN');
                  }
                }}
                placeholder="Connect scanner & scan QR (or check row manually below)..."
              />
              <button type="submit" className="btn btn-primary btn-sm" disabled={scanning || !qrInput.trim() || allPartsCompleted}>
                <ScanLine size={14} /> Scan & Check
              </button>
            </div>
          </form>

          {scanFeedback && (
            <div className={`alert ${scanFeedback.ok ? 'alert-success' : 'alert-danger'}`}>
              {scanFeedback.ok ? <CheckCircle2 size={16} /> : <AlertCircle size={16} />}
              <span>
                <strong>{scanFeedback.message}</strong>
                {scanFeedback.meta ? ` — ${scanFeedback.meta}` : ''}
              </span>
            </div>
          )}

          {remainingLinesAll.length > 0 && (
            <div className="table-wrap" style={{ marginBottom: stationUsedLines.length > 0 ? 16 : 0 }}>
              <div
                style={{
                  padding: '9px 12px',
                  background: '#f8fafc',
                  borderBottom: '1px solid #e2e8f0',
                  fontSize: 12.5,
                  fontWeight: 700,
                  color: '#334155',
                  display: 'flex',
                  justifyContent: 'space-between',
                  alignItems: 'center',
                  flexWrap: 'wrap',
                  gap: 8,
                }}
              >
                <span>Remaining Child Parts ({remainingLinesAll.length})</span>
                {allUsedLines.length > stationUsedLines.length && (
                  <span style={{ fontSize: 12, fontWeight: 500, color: '#64748b' }}>
                    {allUsedLines.length - stationUsedLines.length} part(s) already completed at other stations
                  </span>
                )}
              </div>
              <table>
                <thead>
                  <tr>
                    <th style={{ width: 65 }}>Check</th>
                    <th>Child Part QR</th>
                    <th>Component ID</th>
                    <th>Description</th>
                    <th>Qty</th>
                  </tr>
                </thead>
                <tbody>
                  {remainingLinesAll.map((line) => (
                    <tr key={line.id}>
                      <td>
                        <input
                          type="checkbox"
                          checked={false}
                          disabled={scanning}
                          title="Manual check if scanner is unavailable"
                          onChange={() => consumePart(line.qrCodeId, 'MANUAL_ENTRY')}
                          style={{ width: 17, height: 17, cursor: 'pointer', accentColor: '#2e7d67' }}
                        />
                      </td>
                      <td className="mono" style={{ whiteSpace: 'nowrap' }}><strong>{line.qrCodeId}</strong></td>
                      <td className="mono" style={{ whiteSpace: 'nowrap' }}>{line.componentNumber}</td>
                      <td>{line.description}</td>
                      <td style={{ whiteSpace: 'nowrap' }}><strong>{line.requiredQty} {line.unit}</strong></td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}

          {stationUsedLines.length > 0 && (
            <div className="table-wrap">
              <div style={{ padding: '10px 12px', background: '#ecfdf5', borderBottom: '1px solid #d1fae5', fontSize: 12.5, fontWeight: 700, color: '#065f46' }}>
                Completed at {activeStation?.stationName} ({stationUsedLines.length})
              </div>
              <table>
                <thead>
                  <tr>
                    <th style={{ width: 65 }}>Done</th>
                    <th>Child Part QR</th>
                    <th>Component ID</th>
                    <th>Description</th>
                    <th>Qty</th>
                    <th>Method</th>
                    <th>Operator</th>
                  </tr>
                </thead>
                <tbody>
                  {stationUsedLines.map((line) => (
                    <tr key={line.id} style={{ background: '#edf7f3' }}>
                      <td>
                        <input
                          type="checkbox"
                          checked={true}
                          disabled={scanning}
                          title="Uncheck to restore to remaining list"
                          onChange={() => handleUndoLine(line.id)}
                          style={{ width: 17, height: 17, cursor: 'pointer', accentColor: '#2e7d67' }}
                        />
                      </td>
                      <td className="mono" style={{ whiteSpace: 'nowrap' }}><strong>{line.qrCodeId}</strong></td>
                      <td className="mono" style={{ whiteSpace: 'nowrap' }}>{line.componentNumber}</td>
                      <td>{line.description}</td>
                      <td style={{ whiteSpace: 'nowrap' }}><strong>{line.requiredQty} {line.unit}</strong></td>
                      <td>
                        <span className="badge badge-info">
                          {line.consumptionMethod === 'MANUAL_ENTRY' ? 'Manual' : 'QR Scan'}
                        </span>
                      </td>
                      <td style={{ fontSize: 12, whiteSpace: 'nowrap' }}>
                        <strong>{line.scannedBy || 'Operator'}</strong>
                        {line.scannedAt ? ` • ${formatPlantDateTime(line.scannedAt)}` : ''}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </div>
      )}
    </div>
  );
};
