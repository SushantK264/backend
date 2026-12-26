import React, { useEffect, useState } from 'react';
import {
  AlertCircle,
  Boxes,
  CheckCircle2,
  ClipboardList,
  Download,
  QrCode,
  RefreshCw,
} from 'lucide-react';
import { ApiClientError, masterApi, storeApi } from '../../api/client';
import type { StoreMaterialRequest, StoreMaterialRequestItem } from '../../types';
import { exportRowsToExcel, formatPlantDateTime } from '../../utils/format';
import { useBarcodeScanner } from '../../utils/useBarcodeScanner';
import { executeDirectStickerPrint } from '../production/productionShared';
import { StoreRequestModal } from './StoreRequestModal';

interface StoreRequestsViewProps {
  mode: 'pending' | 'issued';
}

export const StoreRequestsView: React.FC<StoreRequestsViewProps> = ({ mode }) => {
  const [requests, setRequests] = useState<StoreMaterialRequest[]>([]);
  const [selected, setSelected] = useState<StoreMaterialRequest | null>(null);
  const [searchQuery, setSearchQuery] = useState('');
  const [confirmSubmitOpen, setConfirmSubmitOpen] = useState(false);
  const [printingQr, setPrintingQr] = useState(false);
  const [modalNotice, setModalNotice] = useState<{ ok: boolean; text: string } | null>(null);
  const [banner, setBanner] = useState<{ ok: boolean; text: string } | null>(null);
  const [busy, setBusy] = useState(false);

  const isIssuedView = mode === 'issued';

  const loadData = async (keepId?: number) => {
    try {
      const list = await storeApi.getRequests(isIssuedView ? 'COMPLETED' : 'PENDING');
      setRequests(list);
      if (keepId) {
        setSelected(list.find((r) => r.id === keepId) || null);
      }
    } catch (err) {
      setBanner({
        ok: false,
        text: err instanceof ApiClientError ? err.message : 'Failed to load store requests',
      });
    }
  };

  useEffect(() => {
    loadData();
  }, [mode]);

  const handleToggleItem = async (item: StoreMaterialRequestItem) => {
    if (!selected || busy) return;
    setBanner(null);
    try {
      const updated = await storeApi.toggleRequestItem(selected.id, item.id, !item.checked);
      setSelected(updated);
      await loadData(updated.id);
    } catch (err) {
      setBanner({ ok: false, text: err instanceof ApiClientError ? err.message : 'Failed to update checklist' });
    }
  };

  const handleScannerVerifyItem = async (scannedCode: string) => {
    if (!selected || isIssuedView || busy) return;
    const code = scannedCode.trim();
    const match = selected.items.find((i) => i.qrCodeId.trim().toUpperCase() === code.toUpperCase());
    if (!match) {
      setBanner({ ok: false, text: `Scanned QR "${code}" does not match Request ${selected.requestNumber}.` });
      return;
    }
    if (match.checked) {
      setBanner({ ok: true, text: `Already checked ${match.qrCodeId} (${match.componentNumber}).` });
      return;
    }
    setBanner(null);
    try {
      const updated = await storeApi.verifyRequestQr(selected.id, match.qrCodeId);
      setSelected(updated);
      await loadData(updated.id);
      setBanner({ ok: true, text: `Scanner checked ${match.qrCodeId} (${match.componentNumber}).` });
    } catch (err) {
      setBanner({ ok: false, text: err instanceof ApiClientError ? err.message : 'Scanner check failed' });
    }
  };

  useBarcodeScanner({
    enabled: Boolean(selected && !isIssuedView && !confirmSubmitOpen),
    onScan: handleScannerVerifyItem,
  });

  const handleCheckAll = async (checked: boolean) => {
    if (!selected || busy) return;
    setBanner(null);
    setBusy(true);
    try {
      const updated = await storeApi.checkAllRequestItems(selected.id, checked);
      setSelected(updated);
      await loadData(updated.id);
    } catch (err) {
      setBanner({ ok: false, text: err instanceof ApiClientError ? err.message : 'Failed to update checklist' });
    } finally {
      setBusy(false);
    }
  };

  const handleSubmitToProduction = async () => {
    if (!selected || busy) return;
    setBanner(null);
    setBusy(true);
    try {
      const done = await storeApi.completeRequest(selected.id);
      setConfirmSubmitOpen(false);
      setSelected(null);
      await loadData();
      setBanner({
        ok: true,
        text: `Issued materials for Request ${done.requestNumber} (Panel ${done.panelNumber}) to Production.`,
      });
    } catch (err) {
      setBanner({ ok: false, text: err instanceof ApiClientError ? err.message : 'Issue to Production failed' });
    } finally {
      setBusy(false);
    }
  };

  const handlePrintQrStickers = async (req: StoreMaterialRequest) => {
    if (printingQr) return;
    setPrintingQr(true);
    setModalNotice(null);
    setBanner(null);
    try {
      const bom = await masterApi.getBomByNumber(req.bomNumber);
      const res = await executeDirectStickerPrint(bom, req.requestNumber);
      const notice = { ok: true, text: res.message };
      setModalNotice(notice);
      setBanner(notice);
    } catch (err) {
      const msg = err instanceof ApiClientError ? err.message : 'Unable to generate QR stickers';
      setModalNotice({ ok: false, text: msg });
      setBanner({ ok: false, text: msg });
    } finally {
      setPrintingQr(false);
    }
  };

  const filteredRequests = requests.filter((r) => {
    const q = searchQuery.trim().toLowerCase();
    return (
      !q ||
      r.requestNumber.toLowerCase().includes(q) ||
      r.panelNumber.toLowerCase().includes(q) ||
      r.bomNumber.toLowerCase().includes(q) ||
      (r.completedBy || '').toLowerCase().includes(q)
    );
  });

  return (
    <div>
      {banner && (
        <div className={`alert ${banner.ok ? 'alert-success' : 'alert-danger'}`}>
          {banner.ok ? <CheckCircle2 size={16} /> : <AlertCircle size={16} />}
          <span>{banner.text}</span>
        </div>
      )}

      <div className="card">
        <div className="card-header">
          <h3 className="card-title">
            {isIssuedView ? (
              <Boxes size={16} style={{ marginRight: 6, verticalAlign: 'middle' }} />
            ) : (
              <ClipboardList size={16} style={{ marginRight: 6, verticalAlign: 'middle' }} />
            )}
            {isIssuedView
              ? `Issued Materials (${filteredRequests.length})`
              : `Pending Requests (${filteredRequests.length})`}
          </h3>
          <div className="btn-row">
            {isIssuedView && (
              <button
                type="button"
                className="btn btn-secondary btn-sm"
                onClick={() =>
                  exportRowsToExcel(
                    filteredRequests.map((r) => ({
                      'Request ID': r.requestNumber,
                      'Panel #': r.panelNumber,
                      'BOM #': r.bomNumber,
                      'Child Parts': r.items.length,
                      'Issued By': r.completedBy || '-',
                      'Issued Date': r.completedAt ? formatPlantDateTime(r.completedAt) : '-',
                    })),
                    'UNITECH_Issued_Materials.xlsx',
                    'IssuedMaterials'
                  )
                }
              >
                <Download size={14} /> Export Excel
              </button>
            )}
            <button type="button" className="btn btn-secondary btn-sm" onClick={() => loadData()}>
              <RefreshCw size={14} /> Refresh
            </button>
          </div>
        </div>

        <div className="filter-bar">
          <input
            type="text"
            className="filter-input"
            value={searchQuery}
            onChange={(e) => setSearchQuery(e.target.value)}
            placeholder="Search by Request ID, Panel #, or BOM #..."
          />
        </div>

        {filteredRequests.length === 0 ? (
          <div style={{ fontSize: 14, color: '#64748b', padding: '12px 0' }}>
            {isIssuedView ? 'No issued material records yet.' : 'No pending requests from Production.'}
          </div>
        ) : (
          <div className="table-wrap">
            <table>
              <thead>
                <tr>
                  <th>Request ID</th>
                  <th>Panel #</th>
                  <th>BOM #</th>
                  <th>Child Parts</th>
                  {isIssuedView ? (
                    <>
                      <th>Issued By</th>
                      <th>Issued Date</th>
                    </>
                  ) : (
                    <>
                      <th>Request Date</th>
                      <th>Checklist</th>
                    </>
                  )}
                  <th>Action</th>
                </tr>
              </thead>
              <tbody>
                {filteredRequests.map((r) => {
                  const done = r.items.filter((i) => i.checked).length;
                  return (
                    <tr
                      key={r.id}
                      className="row-clickable"
                      onClick={() => {
                        setSelected(r);
                        setConfirmSubmitOpen(false);
                        setModalNotice(null);
                      }}
                    >
                      <td className="mono" style={{ whiteSpace: 'nowrap' }}><strong>{r.requestNumber}</strong></td>
                      <td className="mono" style={{ whiteSpace: 'nowrap' }}><strong>{r.panelNumber}</strong></td>
                      <td className="mono" style={{ whiteSpace: 'nowrap' }}>{r.bomNumber}</td>
                      <td style={{ whiteSpace: 'nowrap' }}><strong>{r.items.length}</strong> parts</td>
                      {isIssuedView ? (
                        <>
                          <td style={{ whiteSpace: 'nowrap' }}>{r.completedBy || '-'}</td>
                          <td style={{ fontSize: 12.5, whiteSpace: 'nowrap' }}>
                            {r.completedAt ? formatPlantDateTime(r.completedAt) : '-'}
                          </td>
                        </>
                      ) : (
                        <>
                          <td style={{ fontSize: 12.5, whiteSpace: 'nowrap' }}>{formatPlantDateTime(r.requestedAt)}</td>
                          <td style={{ whiteSpace: 'nowrap' }}><strong>{done} / {r.items.length}</strong> checked</td>
                        </>
                      )}
                      <td style={{ whiteSpace: 'nowrap' }}>
                        <div className="btn-row" style={{ flexWrap: 'nowrap' }}>
                          <button
                            type="button"
                            className="btn btn-primary btn-sm"
                            onClick={(e) => {
                              e.stopPropagation();
                              setSelected(r);
                              setConfirmSubmitOpen(false);
                              setModalNotice(null);
                            }}
                          >
                            {isIssuedView ? 'View Details' : 'Pick & Issue'}
                          </button>
                          <button
                            type="button"
                            className="btn btn-secondary btn-sm"
                            title="Generate / Print 100x20mm QR Stickers"
                            disabled={printingQr}
                            onClick={(e) => {
                              e.stopPropagation();
                              handlePrintQrStickers(r);
                            }}
                          >
                            <QrCode size={13} /> Print QR
                          </button>
                        </div>
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        )}
      </div>

      <StoreRequestModal
        selected={selected}
        isIssuedView={isIssuedView}
        busy={busy}
        printingQr={printingQr}
        modalNotice={modalNotice}
        confirmSubmitOpen={confirmSubmitOpen}
        onClose={() => {
          setSelected(null);
          setModalNotice(null);
        }}
        onCheckAll={handleCheckAll}
        onToggleItem={handleToggleItem}
        onPrintQrStickers={() => selected && handlePrintQrStickers(selected)}
        onOpenConfirm={() => setConfirmSubmitOpen(true)}
        onCloseConfirm={() => setConfirmSubmitOpen(false)}
        onConfirmIssue={handleSubmitToProduction}
      />
    </div>
  );
};
