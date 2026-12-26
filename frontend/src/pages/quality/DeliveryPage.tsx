import React, { useEffect, useState } from 'react';
import {
  AlertCircle,
  CheckCircle2,
  RefreshCw,
  Truck,
} from 'lucide-react';
import { ApiClientError, traceabilityApi } from '../../api/client';
import type { FinishedProduct } from '../../types';
import { formatPlantDateTime } from '../../utils/format';

export const DeliveryPage: React.FC = () => {
  const [products, setProducts] = useState<FinishedProduct[]>([]);
  const [search, setSearch] = useState('');
  const [filterStatus, setFilterStatus] = useState<'ALL' | 'READY' | 'DELIVERED'>('ALL');
  const [selected, setSelected] = useState<FinishedProduct | null>(null);

  const [customerName, setCustomerName] = useState('');
  const [deliveryReferenceNumber, setDeliveryReferenceNumber] = useState('');
  const [deliveryDate, setDeliveryDate] = useState(new Date().toISOString().slice(0, 10));
  const [banner, setBanner] = useState<{ ok: boolean; text: string } | null>(null);
  const [busy, setBusy] = useState(false);

  const loadProducts = async () => {
    try {
      setProducts(await traceabilityApi.getProducts());
    } catch (err) {
      setBanner({ ok: false, text: err instanceof ApiClientError ? err.message : 'Failed to load approved products' });
    }
  };

  useEffect(() => {
    loadProducts();
  }, []);

  const openDeliverModal = (fp: FinishedProduct) => {
    setSelected(fp);
    setCustomerName(fp.customerName || '');
    setDeliveryReferenceNumber(fp.deliveryReferenceNumber || '');
    setDeliveryDate(fp.deliveryDate ? fp.deliveryDate.slice(0, 10) : new Date().toISOString().slice(0, 10));
  };

  const handleConfirmDelivery = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!selected || busy) return;
    setBusy(true);
    setBanner(null);
    try {
      const updated = await traceabilityApi.deliverProduct(selected.productUid, {
        customerName: customerName.trim(),
        deliveryReferenceNumber: deliveryReferenceNumber.trim(),
        deliveryDate,
      });
      setSelected(null);
      setProducts((prev) => prev.map((p) => (p.productUid === updated.productUid ? updated : p)));
      await loadProducts();
      setBanner({
        ok: true,
        text: `Product ${updated.productUid} marked Delivered to ${updated.customerName} (Ref: ${updated.deliveryReferenceNumber}). Original traceability preserved.`,
      });
    } catch (err) {
      setBanner({ ok: false, text: err instanceof ApiClientError ? err.message : 'Delivery update failed' });
    } finally {
      setBusy(false);
    }
  };

  const filtered = products.filter((fp) => {
    const q = search.trim().toLowerCase();
    const matches =
      !q ||
      fp.productUid.toLowerCase().includes(q) ||
      fp.panelNumber.toLowerCase().includes(q) ||
      (fp.customerName || '').toLowerCase().includes(q) ||
      (fp.deliveryReferenceNumber || '').toLowerCase().includes(q);
    if (!matches) return false;
    if (filterStatus === 'READY') return fp.deliveryStatus !== 'DELIVERED';
    if (filterStatus === 'DELIVERED') return fp.deliveryStatus === 'DELIVERED';
    return true;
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
            <Truck size={16} style={{ marginRight: 6, verticalAlign: 'middle' }} />
            Product Delivery Management ({filtered.length})
          </h3>
          <button type="button" className="btn btn-secondary btn-sm" onClick={loadProducts}>
            <RefreshCw size={14} /> Refresh
          </button>
        </div>

        <div className="filter-bar">
          <input
            type="text"
            className="filter-input"
            value={search}
            onChange={(e) => setSearch(e.target.value)}
            placeholder="Filter by Serial Number, Panel #, Customer, or Delivery Ref..."
          />
          <select
            className="filter-select"
            value={filterStatus}
            onChange={(e) => setFilterStatus(e.target.value as 'ALL' | 'READY' | 'DELIVERED')}
          >
            <option value="ALL">All Products ({products.length})</option>
            <option value="READY">Ready for Delivery</option>
            <option value="DELIVERED">Delivered</option>
          </select>
        </div>

        {filtered.length === 0 ? (
          <div style={{ padding: '12px 0', color: '#64748b', fontSize: 14 }}>
            No approved products matching filter.
          </div>
        ) : (
          <div className="table-wrap">
            <table>
              <thead>
                <tr>
                  <th>Product Serial Number</th>
                  <th>Panel #</th>
                  <th>Request ID</th>
                  <th>Customer Name</th>
                  <th>Delivered By</th>
                  <th>Delivery Reference #</th>
                  <th>Delivery Date</th>
                  <th>Delivery Status</th>
                  <th>Action</th>
                </tr>
              </thead>
              <tbody>
                {filtered.map((fp) => {
                  const isDel = fp.deliveryStatus === 'DELIVERED';
                  return (
                    <tr key={fp.id}>
                      <td className="mono"><strong>{fp.productUid}</strong></td>
                      <td className="mono">{fp.panelNumber}</td>
                      <td className="mono">{fp.productionOrderNumber}</td>
                      <td>{fp.customerName || '-'}</td>
                      <td>{isDel ? (fp.deliveredBy || '-') : '-'}</td>
                      <td className="mono">{fp.deliveryReferenceNumber || '-'}</td>
                      <td style={{ fontSize: 12.5 }}>{isDel ? formatPlantDateTime(fp.deliveryDate) : '-'}</td>
                      <td>
                        {isDel ? (
                          <span className="badge badge-success">Delivered</span>
                        ) : (
                          <span className="badge badge-warning">Approved — Pending Dispatch</span>
                        )}
                      </td>
                      <td>
                        {!isDel ? (
                          <button type="button" className="btn btn-primary btn-sm" onClick={() => openDeliverModal(fp)}>
                            <Truck size={13} /> Record Delivery
                          </button>
                        ) : (
                          <span className="badge badge-neutral">Dispatched</span>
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

      {selected && (
        <div className="modal-backdrop">
          <div className="modal-card" style={{ maxWidth: 500 }}>
            <div className="modal-header">
              <h3 className="card-title">Record Customer Delivery — <span className="mono">{selected.productUid}</span></h3>
              <button type="button" className="btn btn-secondary btn-sm" onClick={() => setSelected(null)}>Close</button>
            </div>
            <div className="modal-body">
              <form id="delivery-form" onSubmit={handleConfirmDelivery} style={{ display: 'flex', flexDirection: 'column', gap: 12 }}>
                <div className="field">
                  <label>Customer Name *</label>
                  <input
                    required
                    value={customerName}
                    onChange={(e) => setCustomerName(e.target.value)}
                    placeholder="e.g. Reliance Power Infrastructure Ltd."
                  />
                </div>
                <div className="field">
                  <label>Delivery Reference / Challan / Invoice # *</label>
                  <input
                    required
                    value={deliveryReferenceNumber}
                    onChange={(e) => setDeliveryReferenceNumber(e.target.value)}
                    placeholder="e.g. DC-2026-1042"
                  />
                </div>
                <div className="field">
                  <label>Delivery Date *</label>
                  <input
                    type="date"
                    required
                    value={deliveryDate}
                    onChange={(e) => setDeliveryDate(e.target.value)}
                  />
                </div>
              </form>
            </div>
            <div className="modal-footer">
              <button type="button" className="btn btn-secondary" onClick={() => setSelected(null)}>Cancel</button>
              <button type="submit" form="delivery-form" className="btn btn-success" disabled={busy}>
                <CheckCircle2 size={14} /> Confirm Delivery
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};
