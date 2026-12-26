import React, { useEffect, useState } from 'react';
import {
  AlertCircle,
  CheckCircle2,
  Edit3,
  Plus,
  Power,
  Trash2,
} from 'lucide-react';
import { ApiClientError, productionApi } from '../../api/client';
import type { Station } from '../../types';
import { statusBadgeClass } from '../../utils/format';

export const StationsPage: React.FC = () => {
  const [stations, setStations] = useState<Station[]>([]);
  const [usedStationIds, setUsedStationIds] = useState<Set<number>>(new Set());
  const [stationSearch, setStationSearch] = useState('');
  const [deleteTarget, setDeleteTarget] = useState<Station | null>(null);
  const [banner, setBanner] = useState<{ ok: boolean; text: string } | null>(null);

  const [stationModalOpen, setStationModalOpen] = useState(false);
  const [editStation, setEditStation] = useState<Station | null>(null);
  const [stationCode, setStationCode] = useState('');
  const [stationName, setStationName] = useState('');
  const [sequenceOrder, setSequenceOrder] = useState(1);

  const loadStations = async () => {
    try {
      const [st, used] = await Promise.all([
        productionApi.getStations(false),
        productionApi.getUsedStationIds().catch(() => [] as number[]),
      ]);
      setStations(st);
      setUsedStationIds(new Set(used));
    } catch (err) {
      setBanner({ ok: false, text: err instanceof ApiClientError ? err.message : 'Failed to load stations' });
    }
  };

  useEffect(() => {
    loadStations();
  }, []);

  const openCreateStation = () => {
    setEditStation(null);
    const nextSeq = stations.length + 1;
    setStationCode(`ST-0${nextSeq}`);
    setStationName(`Station ${nextSeq}`);
    setSequenceOrder(nextSeq);
    setStationModalOpen(true);
  };

  const openEditStation = (s: Station) => {
    setEditStation(s);
    setStationCode(s.stationCode);
    setStationName(s.stationName);
    setSequenceOrder(s.sequenceOrder || 1);
    setStationModalOpen(true);
  };

  const handleSaveStation = async (e: React.FormEvent) => {
    e.preventDefault();
    setBanner(null);
    try {
      if (editStation) {
        await productionApi.updateStation(editStation.id, {
          stationCode: stationCode.trim(),
          stationName: stationName.trim(),
          sequenceOrder: Number(sequenceOrder) || 1,
          active: editStation.active,
        });
        setBanner({ ok: true, text: `Updated station ${stationName}.` });
      } else {
        await productionApi.createStation({
          stationCode: stationCode.trim(),
          stationName: stationName.trim(),
          sequenceOrder: Number(sequenceOrder) || 1,
          active: true,
        });
        setBanner({ ok: true, text: `Added station ${stationName}.` });
      }
      setStationModalOpen(false);
      await loadStations();
    } catch (err) {
      setBanner({ ok: false, text: err instanceof ApiClientError ? err.message : 'Failed to save station' });
    }
  };

  const handleToggleStation = async (s: Station) => {
    try {
      await productionApi.updateStation(s.id, {
        stationCode: s.stationCode,
        stationName: s.stationName,
        sequenceOrder: s.sequenceOrder,
        active: !s.active,
      });
      await loadStations();
    } catch (err) {
      setBanner({ ok: false, text: err instanceof ApiClientError ? err.message : 'Failed to update station status' });
    }
  };

  const confirmDeleteStation = async () => {
    if (!deleteTarget) return;
    setBanner(null);
    try {
      await productionApi.deleteStation(deleteTarget.id);
      setBanner({ ok: true, text: `Deleted station ${deleteTarget.stationName}.` });
      setDeleteTarget(null);
      await loadStations();
    } catch (err) {
      setDeleteTarget(null);
      setBanner({ ok: false, text: err instanceof ApiClientError ? err.message : 'Delete failed' });
    }
  };

  const filteredStations = stations.filter((s) => {
    const q = stationSearch.trim().toLowerCase();
    return !q || s.stationCode.toLowerCase().includes(q) || s.stationName.toLowerCase().includes(q);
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
          <h3 className="card-title">Production Stations ({filteredStations.length})</h3>
          <button type="button" className="btn btn-primary btn-sm" onClick={openCreateStation}>
            <Plus size={14} /> Add New Station
          </button>
        </div>

        <div className="filter-bar">
          <input
            type="text"
            className="filter-input"
            value={stationSearch}
            onChange={(e) => setStationSearch(e.target.value)}
            placeholder="Filter stations by Station Code or Name..."
          />
        </div>

        <div className="table-wrap">
          <table>
            <thead>
              <tr>
                <th>Seq</th>
                <th>Station Code</th>
                <th>Station Name</th>
                <th>Status</th>
                <th>Created By</th>
                <th>Actions</th>
              </tr>
            </thead>
            <tbody>
              {filteredStations.map((s) => (
                <tr key={s.id}>
                  <td><strong>#{s.sequenceOrder}</strong></td>
                  <td className="mono"><strong>{s.stationCode}</strong></td>
                  <td><strong>{s.stationName}</strong></td>
                  <td><span className={statusBadgeClass(s.active ? 'ACTIVE' : 'INACTIVE')}>{s.active ? 'ACTIVE' : 'INACTIVE'}</span></td>
                  <td>{s.createdBy || '-'}</td>
                  <td>
                    <div className="btn-row">
                      <button type="button" className="btn btn-secondary btn-sm" onClick={() => openEditStation(s)}>
                        <Edit3 size={13} /> Edit
                      </button>
                      <button type="button" className="btn btn-secondary btn-sm" onClick={() => handleToggleStation(s)}>
                        <Power size={13} /> {s.active ? 'Disable' : 'Enable'}
                      </button>
                      {usedStationIds.has(s.id) ? (
                        <span
                          className="badge badge-neutral"
                          title="Station has scanned components — disable instead of deleting"
                        >
                          In Use
                        </span>
                      ) : (
                        <button type="button" className="btn btn-danger btn-sm" onClick={() => setDeleteTarget(s)}>
                          <Trash2 size={13} /> Delete
                        </button>
                      )}
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </div>

      {stationModalOpen && (
        <div className="modal-backdrop">
          <div className="modal-card" style={{ maxWidth: 440 }}>
            <div className="modal-header">
              <h3 className="card-title">{editStation ? `Edit Station: ${editStation.stationName}` : 'Add Production Station'}</h3>
              <button type="button" className="btn btn-secondary btn-sm" onClick={() => setStationModalOpen(false)}>Close</button>
            </div>
            <div className="modal-body">
              <form id="station-form" onSubmit={handleSaveStation} style={{ display: 'flex', flexDirection: 'column', gap: 12 }}>
                <div className="field">
                  <label>Station Code *</label>
                  <input required value={stationCode} onChange={(e) => setStationCode(e.target.value)} placeholder="ST-04" />
                </div>
                <div className="field">
                  <label>Station Name *</label>
                  <input required value={stationName} onChange={(e) => setStationName(e.target.value)} placeholder="Station 4" />
                </div>
                <div className="field">
                  <label>Display Sequence Order *</label>
                  <input
                    type="number"
                    min={1}
                    required
                    value={sequenceOrder}
                    onChange={(e) => setSequenceOrder(Number(e.target.value) || 1)}
                  />
                </div>
              </form>
            </div>
            <div className="modal-footer">
              <button type="button" className="btn btn-secondary" onClick={() => setStationModalOpen(false)}>Cancel</button>
              <button type="submit" form="station-form" className="btn btn-primary">Save Station</button>
            </div>
          </div>
        </div>
      )}

      {deleteTarget && (
        <div className="modal-backdrop">
          <div className="modal-card" style={{ maxWidth: 440 }}>
            <div className="modal-header">
              <h3 className="card-title">Delete Station</h3>
              <button type="button" className="btn btn-secondary btn-sm" onClick={() => setDeleteTarget(null)}>Close</button>
            </div>
            <div className="modal-body">
              <p style={{ margin: 0, fontSize: 13.5, color: '#334155' }}>
                Are you sure you want to delete station &ldquo;{deleteTarget.stationName}&rdquo; ({deleteTarget.stationCode})?
              </p>
            </div>
            <div className="modal-footer">
              <button type="button" className="btn btn-secondary" onClick={() => setDeleteTarget(null)}>Cancel</button>
              <button type="button" className="btn btn-danger" onClick={confirmDeleteStation}>
                <Trash2 size={14} /> Confirm Delete
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};
