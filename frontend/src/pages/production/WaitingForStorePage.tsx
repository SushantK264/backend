import React, { useEffect, useState } from 'react';
import {
  AlertCircle,
  CheckCircle2,
  Clock,
  QrCode,
  RefreshCw,
  Trash2,
} from 'lucide-react';
import { ApiClientError, masterApi, productionApi, storeApi } from '../../api/client';
import type { ProductionOrder, StoreMaterialRequest } from '../../types';
import { formatLifecycleStatus, formatPlantDateTime } from '../../utils/format';
import {
  DeleteOrderModal,
  executeDirectStickerPrint,
  totalStickersForOrder,
  WAITING_STORE_STATUSES,
} from './productionShared';

export const WaitingForStorePage: React.FC = () => {
  const [orders, setOrders] = useState<ProductionOrder[]>([]);
  const [storeReqByOrderId, setStoreReqByOrderId] = useState<Record<number, StoreMaterialRequest>>({});
  const [waitingSearch, setWaitingSearch] = useState('');
  const [deleteOrderTarget, setDeleteOrderTarget] = useState<ProductionOrder | null>(null);
  const [banner, setBanner] = useState<{ ok: boolean; text: string } | null>(null);
  const [busy, setBusy] = useState(false);

  const loadData = async () => {
    try {
      const [orderList, allStoreReqs] = await Promise.all([
        productionApi.getOrders(),
        storeApi.getRequests('ALL'),
      ]);
      setOrders(orderList);
      const map: Record<number, StoreMaterialRequest> = {};
      for (const req of allStoreReqs) {
        map[req.productionOrderId] = req;
      }
      setStoreReqByOrderId(map);
    } catch (err) {
      setBanner({ ok: false, text: err instanceof ApiClientError ? err.message : 'Failed to load waiting requests' });
    }
  };

  useEffect(() => {
    loadData();
  }, []);

  const openStickersForOrder = async (order: ProductionOrder) => {
    try {
      const bom = await masterApi.getBomById(order.bomId);
      const printRes = await executeDirectStickerPrint(bom, order.orderNumber);
      setBanner({ ok: true, text: printRes.message });
    } catch (err) {
      setBanner({ ok: false, text: err instanceof ApiClientError ? err.message : 'Failed to process QR stickers' });
    }
  };

  const handleConfirmDeleteOrder = async () => {
    if (!deleteOrderTarget || busy) return;
    setBusy(true);
    setBanner(null);
    try {
      await productionApi.deleteOrder(deleteOrderTarget.id);
      const reqNo = deleteOrderTarget.orderNumber;
      setDeleteOrderTarget(null);
      await loadData();
      setBanner({ ok: true, text: `Deleted Request ${reqNo}.` });
    } catch (err) {
      setBanner({ ok: false, text: err instanceof ApiClientError ? err.message : 'Delete blocked' });
    } finally {
      setBusy(false);
    }
  };

  const waitingStoreOrders = orders.filter((o) => {
    if (!WAITING_STORE_STATUSES.has(o.status)) return false;
    const q = waitingSearch.trim().toLowerCase();
    return (
      !q ||
      o.orderNumber.toLowerCase().includes(q) ||
      o.panelNumber.toLowerCase().includes(q) ||
      o.bomNumber.toLowerCase().includes(q)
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
            <Clock size={16} style={{ marginRight: 6, verticalAlign: 'middle' }} />
            Waiting for Store ({waitingStoreOrders.length})
          </h3>
          <button type="button" className="btn btn-secondary btn-sm" onClick={() => loadData()}>
            <RefreshCw size={14} /> Refresh
          </button>
        </div>

        <div className="filter-bar">
          <input
            type="text"
            className="filter-input"
            value={waitingSearch}
            onChange={(e) => setWaitingSearch(e.target.value)}
            placeholder="Search Request ID, Panel #, or BOM #..."
          />
        </div>

        {waitingStoreOrders.length === 0 ? (
          <div style={{ padding: '12px 0', color: '#64748b', fontSize: 14 }}>
            No requests currently waiting at Store.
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
                  <th>Stickers</th>
                  <th>Submitted</th>
                  <th>Status</th>
                  <th>Actions</th>
                </tr>
              </thead>
              <tbody>
                {waitingStoreOrders.map((o) => {
                  const st = formatLifecycleStatus(o.status);
                  const storeReq = storeReqByOrderId[o.id];
                  const checkedInStore = storeReq ? storeReq.items.filter((i) => i.checked).length : 0;
                  const stickerCount = totalStickersForOrder(o);
                  return (
                    <tr key={o.id}>
                      <td className="mono" style={{ whiteSpace: 'nowrap' }}><strong>{o.orderNumber}</strong></td>
                      <td className="mono" style={{ whiteSpace: 'nowrap' }}><strong>{o.panelNumber}</strong></td>
                      <td className="mono" style={{ whiteSpace: 'nowrap' }}>{o.bomNumber}</td>
                      <td style={{ whiteSpace: 'nowrap' }}><strong>{o.lines.length}</strong> parts</td>
                      <td style={{ whiteSpace: 'nowrap' }}><strong>{stickerCount}</strong> QR</td>
                      <td style={{ fontSize: 12, whiteSpace: 'nowrap' }}>
                        {o.storeSubmittedAt ? formatPlantDateTime(o.storeSubmittedAt) : (storeReq ? formatPlantDateTime(storeReq.requestedAt) : '-')}
                      </td>
                      <td style={{ whiteSpace: 'nowrap' }}>
                        <span className={st.badgeClass}>
                          {checkedInStore > 0 ? `Picking (${checkedInStore}/${o.lines.length})` : st.label}
                        </span>
                      </td>
                      <td style={{ whiteSpace: 'nowrap' }}>
                        <div className="btn-row" style={{ flexWrap: 'nowrap' }}>
                          <button
                            type="button"
                            className="btn btn-primary btn-sm"
                            onClick={() => openStickersForOrder(o)}
                          >
                            <QrCode size={13} /> Print Stickers ({stickerCount})
                          </button>
                          {checkedInStore === 0 && (
                            <button
                              type="button"
                              className="btn btn-danger btn-sm"
                              title="Delete Request"
                              disabled={busy}
                              onClick={() => setDeleteOrderTarget(o)}
                            >
                              <Trash2 size={13} />
                            </button>
                          )}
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

      <DeleteOrderModal
        order={deleteOrderTarget}
        busy={busy}
        onCancel={() => setDeleteOrderTarget(null)}
        onConfirm={handleConfirmDeleteOrder}
      />
    </div>
  );
};
