import React, { Suspense, useEffect, useState } from 'react';
import { NavLink, Outlet, useNavigate } from 'react-router-dom';
import {
  Boxes,
  CheckCircle2,
  ClipboardCheck,
  ClipboardList,
  Clock,
  FileSearch,
  KeyRound,
  LogOut,
  ScanLine,
  ShieldCheck,
  Truck,
  Upload,
  Users,
  Wrench,
} from 'lucide-react';
import { useAuth } from '../context/AuthContext';
import { authApi, ApiClientError } from '../api/client';
import { ROUTES } from '../config/routes';
import type { Department } from '../types';

interface NavItem {
  to: string;
  label: string;
  icon: React.ReactNode;
  hideForAdmin?: boolean;
}

interface NavGroup {
  title: string;
  departments?: Department[];
  adminOnly?: boolean;
  items: NavItem[];
}

const NAV_GROUPS: NavGroup[] = [
  {
    title: 'Production',
    departments: ['PRODUCTION'],
    items: [
      { to: ROUTES.productionUploadBom, label: 'Upload BOM', icon: <Upload size={15} /> },
      { to: ROUTES.productionWaitingStore, label: 'Waiting for Store', icon: <Clock size={15} /> },
      { to: ROUTES.productionAssembly, label: 'Assembly', icon: <ScanLine size={15} /> },
      { to: ROUTES.panelStatus, label: 'Panel Traceability', icon: <FileSearch size={15} />, hideForAdmin: true },
    ],
  },
  {
    title: 'Store',
    departments: ['STORE'],
    items: [
      { to: ROUTES.storePending, label: 'Pending Requests', icon: <ClipboardList size={15} /> },
      { to: ROUTES.storeIssued, label: 'Issued Materials', icon: <Boxes size={15} /> },
    ],
  },
  {
    title: 'Quality',
    departments: ['QUALITY'],
    items: [
      { to: ROUTES.qualityInspections, label: 'Quality Inspections', icon: <ClipboardCheck size={15} /> },
      { to: ROUTES.qualityDelivery, label: 'Product Delivery', icon: <Truck size={15} /> },
      { to: ROUTES.qualityReplacements, label: 'After-Sales Replace', icon: <Wrench size={15} /> },
      { to: ROUTES.panelStatus, label: 'Panel Traceability', icon: <FileSearch size={15} />, hideForAdmin: true },
    ],
  },
  {
    title: 'System Admin',
    adminOnly: true,
    items: [
      { to: ROUTES.adminUsers, label: 'Users', icon: <Users size={15} /> },
      { to: ROUTES.adminStations, label: 'Stations', icon: <Wrench size={15} /> },
      { to: ROUTES.panelStatus, label: 'Panel Traceability', icon: <FileSearch size={15} /> },
      { to: ROUTES.adminAudit, label: 'Audit Trail', icon: <ShieldCheck size={15} /> },
    ],
  },
];

export const Layout: React.FC = () => {
  const { session, logout, hasDepartment, isAdmin } = useAuth();
  const navigate = useNavigate();
  const [showPwdModal, setShowPwdModal] = useState(false);
  const [oldPassword, setOldPassword] = useState('');
  const [newPassword, setNewPassword] = useState('');
  const [pwdMsg, setPwdMsg] = useState<{ ok: boolean; text: string } | null>(null);

  const displayName = session?.fullName || session?.username || 'User';

  useEffect(() => {
    document.title = 'Child Part Traceability — UNI-TECH Automation';
  }, []);

  const handleLogout = async () => {
    await logout();
    navigate(ROUTES.login, { replace: true });
  };

  const handlePasswordSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setPwdMsg(null);
    try {
      await authApi.changePassword(oldPassword, newPassword);
      setPwdMsg({ ok: true, text: 'Password updated successfully.' });
      setOldPassword('');
      setNewPassword('');
    } catch (err) {
      const msg = err instanceof ApiClientError ? err.message : 'Failed to update password';
      setPwdMsg({ ok: false, text: msg });
    }
  };

  const visibleGroups = NAV_GROUPS.filter((grp) => {
    if (!session) return false;
    if (grp.adminOnly) return isAdmin();
    if (grp.departments) return hasDepartment(...grp.departments);
    return true;
  });

  return (
    <div className="app-shell">
      <aside className="sidebar">
        <div className="sidebar-brand">
          <div className="brand-logo-box">
            <img src="/company-logo.png" alt="UNI-TECH Logo" />
          </div>
          <div>
            <div className="brand-kicker">UNI-TECH Automation</div>
            <div className="brand-title">Child Part Traceability</div>
          </div>
        </div>
        <nav className="sidebar-nav">
          {visibleGroups.map((grp) => (
            <React.Fragment key={grp.title}>
              <div className="nav-section-title">{grp.title}</div>
              {grp.items
                .filter((item) => !(isAdmin() && item.hideForAdmin))
                .map((item) => (
                  <NavLink
                  key={item.to}
                  to={item.to}
                  className={({ isActive }) => `nav-link${isActive ? ' active' : ''}`}
                >
                  {item.icon}
                  <span>{item.label}</span>
                </NavLink>
              ))}
            </React.Fragment>
          ))}
        </nav>

        <div className="sidebar-bottom">
          <button
            type="button"
            className="sidebar-action"
            onClick={() => {
              setPwdMsg(null);
              setShowPwdModal(true);
            }}
          >
            <KeyRound size={15} />
            <span>Change Password</span>
          </button>
          <button type="button" className="sidebar-action danger" onClick={handleLogout}>
            <LogOut size={15} />
            <span>Sign Out</span>
          </button>
        </div>
      </aside>

      <div className="main-area">
        <header className="topbar">
          <div className="topbar-right">
            <div className="welcome-badge">
              <span className="welcome-title">
                <span className="welcome-prefix">Welcome,</span> {displayName}
              </span>
            </div>
          </div>
        </header>

        <main className="content-body">
          <Suspense fallback={null}>
            <Outlet />
          </Suspense>
        </main>
      </div>

      {showPwdModal && (
        <div className="modal-backdrop">
          <div className="modal-card" style={{ maxWidth: 420 }}>
            <div className="modal-header">
              <h3 className="card-title">Change Password</h3>
              <button
                type="button"
                className="btn btn-secondary btn-sm"
                onClick={() => setShowPwdModal(false)}
              >
                Close
              </button>
            </div>
            <div className="modal-body">
              {pwdMsg && (
                <div className={`alert ${pwdMsg.ok ? 'alert-success' : 'alert-danger'}`}>
                  {pwdMsg.ok && <CheckCircle2 size={16} />}
                  <span>{pwdMsg.text}</span>
                </div>
              )}
              <form id="pwd-form" onSubmit={handlePasswordSubmit} style={{ display: 'flex', flexDirection: 'column', gap: 12 }}>
                <div className="field">
                  <label>Current Password</label>
                  <input
                    type="password"
                    required
                    value={oldPassword}
                    onChange={(e) => setOldPassword(e.target.value)}
                  />
                </div>
                <div className="field">
                  <label>New Password (min 8 chars)</label>
                  <input
                    type="password"
                    required
                    minLength={8}
                    value={newPassword}
                    onChange={(e) => setNewPassword(e.target.value)}
                  />
                </div>
              </form>
            </div>
            <div className="modal-footer">
              <button type="button" className="btn btn-secondary" onClick={() => setShowPwdModal(false)}>
                Cancel
              </button>
              <button type="submit" form="pwd-form" className="btn btn-primary">
                Update Password
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};
