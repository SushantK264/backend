import React, { useEffect, useState } from 'react';
import { Download, RefreshCw, ShieldCheck } from 'lucide-react';
import { ApiClientError, traceabilityApi } from '../../api/client';
import type { EnterpriseAuditEvent } from '../../types';
import { exportRowsToExcel, formatLifecycleStatus, formatPlantDateTime } from '../../utils/format';

export const AuditTrailPage: React.FC = () => {
  const [events, setEvents] = useState<EnterpriseAuditEvent[]>([]);
  const [requestFilter, setRequestFilter] = useState('');
  const [serialFilter, setSerialFilter] = useState('');
  const [deptFilter, setDeptFilter] = useState('ALL');
  const [actionFilter, setActionFilter] = useState('');
  const [error, setError] = useState<string | null>(null);

  const loadAudit = async () => {
    setError(null);
    try {
      const list = await traceabilityApi.getAuditLogs({
        requestNumber: requestFilter.trim() || undefined,
        serialNumber: serialFilter.trim() || undefined,
        department: deptFilter !== 'ALL' ? deptFilter : undefined,
        action: actionFilter.trim() || undefined,
      });
      setEvents(list);
    } catch (err) {
      setError(err instanceof ApiClientError ? err.message : 'Failed to load audit trail');
    }
  };

  useEffect(() => {
    loadAudit();
  }, [deptFilter]);

  return (
    <div>
      {error && (
        <div className="alert alert-danger">
          <span>{error}</span>
        </div>
      )}

      <div className="card">
        <div className="card-header">
          <h3 className="card-title">
            <ShieldCheck size={16} style={{ marginRight: 6, verticalAlign: 'middle' }} />
            Enterprise Audit Trail ({events.length})
          </h3>
          <div className="btn-row">
            <button
              type="button"
              className="btn btn-secondary btn-sm"
              onClick={() =>
                exportRowsToExcel(
                  events.map((e) => ({
                    'Date & Time': formatPlantDateTime(e.occurredAt),
                    'User ID': e.userId,
                    Role: e.userRole,
                    Department: e.department,
                    'Action Performed': e.action,
                    'Previous Status': e.previousStatus || '-',
                    'New Status': e.newStatus || '-',
                    'Request ID': e.requestNumber || '-',
                    'Serial Number': e.productSerialNumber || '-',
                    'Panel #': e.panelNumber || '-',
                    Details: e.details || '-',
                  })),
                  'UNITECH_Audit_Trail.xlsx',
                  'AuditTrail'
                )
              }
            >
              <Download size={14} /> Export Excel
            </button>
            <button type="button" className="btn btn-secondary btn-sm" onClick={loadAudit}>
              <RefreshCw size={14} /> Refresh
            </button>
          </div>
        </div>

        <form
          onSubmit={(e) => {
            e.preventDefault();
            loadAudit();
          }}
          className="filter-bar"
        >
          <input
            type="text"
            className="filter-input"
            value={requestFilter}
            onChange={(e) => setRequestFilter(e.target.value)}
            placeholder="Filter by Request ID (REQ-...)..."
          />
          <input
            type="text"
            className="filter-input"
            value={serialFilter}
            onChange={(e) => setSerialFilter(e.target.value)}
            placeholder="Filter by Serial # (SN-...)..."
          />
          <input
            type="text"
            className="filter-input"
            value={actionFilter}
            onChange={(e) => setActionFilter(e.target.value)}
            placeholder="Filter by Action..."
          />
          <select
            className="filter-select"
            value={deptFilter}
            onChange={(e) => setDeptFilter(e.target.value)}
          >
            <option value="ALL">All Departments</option>
            <option value="PRODUCTION">Production</option>
            <option value="STORE">Store</option>
            <option value="QUALITY">Quality</option>
          </select>
          <button type="submit" className="btn btn-primary btn-sm">Apply</button>
        </form>

        <div className="table-wrap">
          <table>
            <thead>
              <tr>
                <th>Date & Time</th>
                <th>User ID</th>
                <th>Role / Dept</th>
                <th>Action Performed</th>
                <th>Previous → New Status</th>
                <th>Request ID</th>
                <th>Product Serial #</th>
                <th>Details</th>
              </tr>
            </thead>
            <tbody>
              {events.map((ev) => (
                <tr key={ev.id}>
                  <td style={{ fontSize: 12 }}>{formatPlantDateTime(ev.occurredAt)}</td>
                  <td><strong>{ev.userId}</strong></td>
                  <td style={{ fontSize: 12 }}>{ev.userRole} / {ev.department}</td>
                  <td className="mono" style={{ fontSize: 12 }}><strong>{ev.action}</strong></td>
                  <td style={{ fontSize: 12 }}>
                    {ev.previousStatus ? formatLifecycleStatus(ev.previousStatus).label : '-'}
                    {' → '}
                    <strong>{ev.newStatus ? formatLifecycleStatus(ev.newStatus).label : '-'}</strong>
                  </td>
                  <td className="mono" style={{ fontSize: 12 }}>{ev.requestNumber || '-'}</td>
                  <td className="mono" style={{ fontSize: 12 }}>{ev.productSerialNumber || '-'}</td>
                  <td style={{ fontSize: 12.5 }}>{ev.details || '-'}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </div>
    </div>
  );
};
