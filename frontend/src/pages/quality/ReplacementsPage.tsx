import React, { useState } from 'react';
import {
  AlertCircle,
  CheckCircle2,
  QrCode,
  Search,
  Wrench,
} from 'lucide-react';
import { ApiClientError, traceabilityApi } from '../../api/client';
import type { FinishedProduct, GenealogyLink } from '../../types';
import { formatPlantDateTime } from '../../utils/format';
import { useBarcodeScanner } from '../../utils/useBarcodeScanner';

export const ReplacementsPage: React.FC = () => {
  const [searchType, setSearchType] = useState<'auto' | 'serial' | 'qr'>('auto');
  const [searchValue, setSearchValue] = useState('');
  const [product, setProduct] = useState<FinishedProduct | null>(null);
  const [targetLink, setTargetLink] = useState<GenealogyLink | null>(null);

  const [replacementChildPartId, setReplacementChildPartId] = useState('');
  const [replacementComponentId, setReplacementComponentId] = useState('');
  const [replacementDate, setReplacementDate] = useState(new Date().toISOString().slice(0, 10));
  const [replacementReason, setReplacementReason] = useState('');
  const [serviceReference, setServiceReference] = useState('');
  const [replacedBy, setReplacedBy] = useState('');
  const [banner, setBanner] = useState<{ ok: boolean; text: string } | null>(null);
  const [busy, setBusy] = useState(false);

  const runLookupValue = async (valRaw: string, mode = searchType) => {
    const val = valRaw.trim();
    if (!val) return;
    setBanner(null);
    setTargetLink(null);
    try {
      const fp =
        mode === 'auto'
          ? await traceabilityApi.lookupSmart(val)
          : mode === 'qr'
            ? await traceabilityApi.lookupMainQr(val)
            : await traceabilityApi.getByUid(val);
      setProduct(fp);
    } catch (err) {
      setProduct(null);
      setBanner({ ok: false, text: err instanceof ApiClientError ? err.message : 'Product not found' });
    }
  };

  const handleLookup = async (e: React.FormEvent) => {
    e.preventDefault();
    await runLookupValue(searchValue, searchType);
  };

  useBarcodeScanner({
    enabled: !targetLink,
    onScan: (code) => {
      setSearchValue(code);
      runLookupValue(code, 'auto');
    },
  });

  const openReplacementModal = (link: GenealogyLink) => {
    setTargetLink(link);
    setReplacementChildPartId('');
    setReplacementComponentId(link.componentNumber);
    setReplacementDate(new Date().toISOString().slice(0, 10));
    setReplacementReason('');
    setServiceReference('');
    setReplacedBy('');
  };

  const handleRecordReplacement = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!product || !targetLink || busy) return;
    setBusy(true);
    setBanner(null);
    try {
      const updated = await traceabilityApi.recordReplacement(product.productUid, {
        genealogyLinkId: targetLink.id,
        originalChildPartId: targetLink.qrCodeId,
        replacementChildPartId: replacementChildPartId.trim(),
        replacementComponentId: replacementComponentId.trim() || targetLink.componentNumber,
        replacementDate,
        replacementReason: replacementReason.trim(),
        replacedBy: replacedBy.trim() || undefined,
        serviceReference: serviceReference.trim(),
      });
      setProduct(updated);
      setTargetLink(null);
      setBanner({
        ok: true,
        text: `Replacement Recorded on ${updated.productUid}: ${targetLink.qrCodeId} -> ${replacementChildPartId.trim()}. Original traceability permanently preserved.`,
      });
    } catch (err) {
      setBanner({ ok: false, text: err instanceof ApiClientError ? err.message : 'Replacement recording failed' });
    } finally {
      setBusy(false);
    }
  };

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
            <Wrench size={16} style={{ marginRight: 6, verticalAlign: 'middle' }} />
            After-Delivery Child Part Replacement & Field Service
          </h3>
        </div>
        <form onSubmit={handleLookup} className="btn-row">
          <select
            value={searchType}
            onChange={(e) => setSearchType(e.target.value as 'auto' | 'serial' | 'qr')}
            style={{ padding: '9px 12px', borderRadius: 7, border: '1px solid #cbd5e1', fontSize: 13.5 }}
          >
            <option value="auto">Scan Final QR or Product #</option>
            <option value="serial">Product Serial Number</option>
            <option value="qr">Final Product QR (UT-FP-...)</option>
          </select>
          <input
            type="text"
            autoFocus
            className="scan-input"
            style={{ flex: 1, minWidth: 260 }}
            value={searchValue}
            onChange={(e) => setSearchValue(e.target.value)}
            onKeyDown={(e) => {
              if (e.key === 'Tab' && searchValue.trim().length >= 3) {
                e.preventDefault();
                runLookupValue(searchValue, searchType);
              }
            }}
            placeholder="Scan Final Product QR or enter Product Serial Number..."
          />
          <button type="submit" className="btn btn-primary">
            <Search size={15} /> Load Product Parts
          </button>
        </form>
      </div>

      {product && (
        <>
          <div className="card">
            <div className="card-header">
              <div>
                <h3 className="card-title">
                  <QrCode size={15} style={{ marginRight: 6, verticalAlign: 'middle' }} />
                  Product <span className="mono">{product.productUid}</span> — Panel{' '}
                  <span className="mono">{product.panelNumber}</span>
                </h3>
                <div style={{ fontSize: 12.5, color: '#64748b' }}>
                  Customer: <strong>{product.customerName || 'In Plant'}</strong> | Delivery Ref:{' '}
                  <strong className="mono">{product.deliveryReferenceNumber || '-'}</strong> | Original Records Retained Permanently
                </div>
              </div>
              <div style={{ display: 'flex', gap: 6 }}>
                {product.deliveryStatus === 'DELIVERED' && <span className="badge badge-success">Delivered</span>}
                {product.hasReplacement && <span className="badge badge-warning">Replacement Recorded</span>}
              </div>
            </div>

            <div className="table-wrap">
              <table>
                <thead>
                  <tr>
                    <th>Original Child Part ID</th>
                    <th>Component ID</th>
                    <th>Description</th>
                    <th>Station</th>
                    <th>Used By / Time</th>
                    <th>Lifecycle Status</th>
                    <th>Action</th>
                  </tr>
                </thead>
                <tbody>
                  {(product.genealogyLinks || []).map((g) => (
                    <tr key={g.id} style={{ background: g.lifecycleStatus === 'REPLACED' ? '#fffbeb' : undefined }}>
                      <td className="mono"><strong>{g.qrCodeId}</strong></td>
                      <td className="mono">{g.componentNumber}</td>
                      <td>{g.componentDescription}</td>
                      <td><span className="badge badge-info">{g.stationName || 'General'}</span></td>
                      <td style={{ fontSize: 12 }}>
                        <strong>{g.scannedBy || '-'}</strong> | {formatPlantDateTime(g.scannedAt)}
                      </td>
                      <td>
                        {g.lifecycleStatus === 'REPLACED' ? (
                          <span className="badge badge-warning">Replaced (Original Preserved)</span>
                        ) : (
                          <span className="badge badge-success">Active</span>
                        )}
                      </td>
                      <td>
                        <button
                          type="button"
                          className="btn btn-primary btn-sm"
                          onClick={() => openReplacementModal(g)}
                        >
                          <Wrench size={13} /> Record Replacement
                        </button>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>

          {product.replacements && product.replacements.length > 0 && (
            <div className="card">
              <div className="card-header">
                <h3 className="card-title">Complete Original & Replacement History ({product.replacements.length})</h3>
              </div>
              <div className="table-wrap">
                <table>
                  <thead>
                    <tr>
                      <th>Original Child Part ID</th>
                      <th>Original Component ID</th>
                      <th>Replacement Child Part ID</th>
                      <th>Replacement Date</th>
                      <th>Reason</th>
                      <th>Replaced By</th>
                      <th>Service Reference</th>
                    </tr>
                  </thead>
                  <tbody>
                    {product.replacements.map((r) => (
                      <tr key={r.id}>
                        <td className="mono">{r.originalChildPartId}</td>
                        <td className="mono">{r.originalComponentId}</td>
                        <td className="mono"><strong>{r.replacementChildPartId}</strong></td>
                        <td style={{ fontSize: 12 }}>{formatPlantDateTime(r.replacementDate)}</td>
                        <td>{r.replacementReason}</td>
                        <td>{r.replacedBy}</td>
                        <td className="mono"><strong>{r.serviceReference}</strong></td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </div>
          )}
        </>
      )}

      {targetLink && product && (
        <div className="modal-backdrop">
          <div className="modal-card" style={{ maxWidth: 540 }}>
            <div className="modal-header">
              <h3 className="card-title">
                Record Replacement for <span className="mono">{targetLink.qrCodeId}</span>
              </h3>
              <button type="button" className="btn btn-secondary btn-sm" onClick={() => setTargetLink(null)}>Close</button>
            </div>
            <div className="modal-body">
              <div style={{ fontSize: 13, background: '#f8fafc', padding: 10, borderRadius: 6, marginBottom: 12 }}>
                Original Component: <strong className="mono">{targetLink.componentNumber}</strong> — {targetLink.componentDescription}
              </div>
              <form id="replacement-form" onSubmit={handleRecordReplacement} style={{ display: 'flex', flexDirection: 'column', gap: 11 }}>
                <div className="field">
                  <label>Replacement Child Part Unique ID *</label>
                  <input
                    required
                    value={replacementChildPartId}
                    onChange={(e) => setReplacementChildPartId(e.target.value)}
                    placeholder="Scan or enter new spare part QR e.g. CP001-SPARE-001"
                  />
                </div>
                <div className="field">
                  <label>Replacement Component ID</label>
                  <input
                    value={replacementComponentId}
                    onChange={(e) => setReplacementComponentId(e.target.value)}
                  />
                </div>
                <div className="field">
                  <label>Service / Replacement Reference *</label>
                  <input
                    required
                    value={serviceReference}
                    onChange={(e) => setServiceReference(e.target.value)}
                    placeholder="e.g. SRV-2026-089"
                  />
                </div>
                <div className="field">
                  <label>Replacement Reason *</label>
                  <input
                    required
                    value={replacementReason}
                    onChange={(e) => setReplacementReason(e.target.value)}
                    placeholder="Describe failure cause and replacement detail..."
                  />
                </div>
                <div className="form-grid">
                  <div className="field">
                    <label>Replaced By (Technician)</label>
                    <input
                      value={replacedBy}
                      onChange={(e) => setReplacedBy(e.target.value)}
                      placeholder="Defaults to logged-in user"
                    />
                  </div>
                  <div className="field">
                    <label>Replacement Date *</label>
                    <input
                      type="date"
                      required
                      value={replacementDate}
                      onChange={(e) => setReplacementDate(e.target.value)}
                    />
                  </div>
                </div>
              </form>
            </div>
            <div className="modal-footer">
              <button type="button" className="btn btn-secondary" onClick={() => setTargetLink(null)}>Cancel</button>
              <button type="submit" form="replacement-form" className="btn btn-primary" disabled={busy}>
                <CheckCircle2 size={14} /> Save Replacement Record
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};
