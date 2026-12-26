import React from 'react';
import { AlertCircle, CheckCircle2, Printer, QrCode } from 'lucide-react';
import type { StoreMaterialRequest, StoreMaterialRequestItem } from '../../types';
import { formatPlantDateTime } from '../../utils/format';

interface StoreRequestModalProps {
  selected: StoreMaterialRequest | null;
  isIssuedView: boolean;
  busy: boolean;
  printingQr?: boolean;
  modalNotice?: { ok: boolean; text: string } | null;
  confirmSubmitOpen: boolean;
  onClose: () => void;
  onCheckAll: (checked: boolean) => void;
  onToggleItem: (item: StoreMaterialRequestItem) => void;
  onPrintQrStickers?: () => void;
  onOpenConfirm: () => void;
  onCloseConfirm: () => void;
  onConfirmIssue: () => void;
}

export const StoreRequestModal: React.FC<StoreRequestModalProps> = ({
  selected,
  isIssuedView,
  busy,
  printingQr = false,
  modalNotice = null,
  confirmSubmitOpen,
  onClose,
  onCheckAll,
  onToggleItem,
  onPrintQrStickers,
  onOpenConfirm,
  onCloseConfirm,
  onConfirmIssue,
}) => {
  if (!selected) return null;

  const checkedCount = selected.items.filter((i) => i.checked).length;
  const totalCount = selected.items.length;
  const allChecked = totalCount > 0 && checkedCount === totalCount;

  return (
    <>
      <div className="modal-backdrop">
        <div className="modal-card wide" style={{ maxWidth: 960 }}>
          <div className="modal-header">
            <div>
              <h3 className="card-title">
                {isIssuedView ? 'Issued Material' : 'Pending Request'}{' '}
                <span className="mono">{selected.requestNumber}</span> — Panel{' '}
                <span className="mono">{selected.panelNumber}</span>
              </h3>
              <div style={{ fontSize: 12.5, color: '#64748b' }}>
                BOM <strong className="mono">{selected.bomNumber}</strong>
                {isIssuedView ? (
                  <> • Issued By: <strong>{selected.completedBy || '-'}</strong> ({formatPlantDateTime(selected.completedAt)})</>
                ) : (
                  <> • Confirmed: <strong>{checkedCount} / {totalCount}</strong></>
                )}
              </div>
            </div>
            <button type="button" className="btn btn-secondary btn-sm" onClick={onClose}>
              Close
            </button>
          </div>

          <div className="modal-body">
            {modalNotice && (
              <div className={`alert ${modalNotice.ok ? 'alert-success' : 'alert-danger'}`} style={{ marginBottom: 12 }}>
                {modalNotice.ok ? <CheckCircle2 size={16} /> : <AlertCircle size={16} />}
                <span>{modalNotice.text}</span>
              </div>
            )}
            <div className="table-wrap">
              <table>
                <thead>
                  <tr>
                    {!isIssuedView && (
                      <th style={{ width: 78 }}>
                        <label style={{ display: 'inline-flex', alignItems: 'center', gap: 6, cursor: 'pointer' }}>
                          <input
                            type="checkbox"
                            checked={allChecked}
                            disabled={busy}
                            onChange={() => onCheckAll(!allChecked)}
                            style={{ width: 17, height: 17, cursor: 'pointer', accentColor: '#2e7d67' }}
                          />
                          <span>All</span>
                        </label>
                      </th>
                    )}
                    <th>Child Part QR</th>
                    <th>Component ID</th>
                    <th>Description</th>
                    <th>Qty</th>
                  </tr>
                </thead>
                <tbody>
                  {selected.items.map((item) => (
                    <tr key={item.id} style={{ background: item.checked ? '#edf7f3' : undefined }}>
                      {!isIssuedView && (
                        <td>
                          <input
                            type="checkbox"
                            checked={item.checked}
                            disabled={busy}
                            onChange={() => onToggleItem(item)}
                            style={{ width: 18, height: 18, cursor: 'pointer', accentColor: '#2e7d67' }}
                          />
                        </td>
                      )}
                      <td className="mono" style={{ whiteSpace: 'nowrap' }}><strong>{item.qrCodeId}</strong></td>
                      <td className="mono" style={{ whiteSpace: 'nowrap' }}>{item.componentNumber}</td>
                      <td>{item.description}</td>
                      <td style={{ whiteSpace: 'nowrap' }}><strong>{item.quantity} {item.unit}</strong></td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>

          <div className="modal-footer">
            <div style={{ fontSize: 13, color: '#475569' }}>
              {isIssuedView
                ? `${totalCount} child part(s) issued to Production`
                : `${checkedCount} of ${totalCount} required child parts confirmed`}
            </div>
            {!isIssuedView ? (
              <div className="btn-row">
                {onPrintQrStickers && (
                  <button
                    type="button"
                    className="btn btn-primary"
                    disabled={printingQr || busy}
                    onClick={onPrintQrStickers}
                  >
                    <QrCode size={15} /> {printingQr ? 'Preparing QR...' : 'Print QR Stickers'}
                  </button>
                )}
                <button type="button" className="btn btn-secondary" onClick={onClose}>
                  Cancel
                </button>
                <button
                  type="button"
                  className="btn btn-success"
                  disabled={!allChecked || busy}
                  onClick={onOpenConfirm}
                >
                  <CheckCircle2 size={15} /> Issue to Production
                </button>
              </div>
            ) : (
              <div className="btn-row">
                {onPrintQrStickers && (
                  <button
                    type="button"
                    className="btn btn-primary"
                    disabled={printingQr}
                    onClick={onPrintQrStickers}
                  >
                    <Printer size={15} /> {printingQr ? 'Preparing QR...' : 'Print QR Stickers'}
                  </button>
                )}
                <button type="button" className="btn btn-secondary" onClick={onClose}>
                  Close
                </button>
              </div>
            )}
          </div>
        </div>
      </div>

      {confirmSubmitOpen && (
        <div className="modal-backdrop">
          <div className="modal-card" style={{ maxWidth: 460 }}>
            <div className="modal-header">
              <h3 className="card-title">Confirm Issue to Production</h3>
              <button type="button" className="btn btn-secondary btn-sm" onClick={onCloseConfirm}>
                Close
              </button>
            </div>
            <div className="modal-body">
              <p style={{ margin: 0, fontSize: 13.5, color: '#334155' }}>
                Issue Request <strong className="mono">{selected.requestNumber}</strong> (Panel{' '}
                <strong className="mono">{selected.panelNumber}</strong>) with all{' '}
                <strong>{selected.items.length}</strong> child parts to Production?
              </p>
            </div>
            <div className="modal-footer">
              <button type="button" className="btn btn-secondary" onClick={onCloseConfirm}>
                Cancel
              </button>
              <button type="button" className="btn btn-success" disabled={busy} onClick={onConfirmIssue}>
                Confirm Issue to Production
              </button>
            </div>
          </div>
        </div>
      )}
    </>
  );
};
