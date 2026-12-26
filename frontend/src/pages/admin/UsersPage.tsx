import React, { useEffect, useState } from 'react';
import {
  AlertCircle,
  CheckCircle2,
  Edit3,
  Plus,
  Power,
  Trash2,
} from 'lucide-react';
import { ApiClientError, authApi } from '../../api/client';
import { useAuth } from '../../context/AuthContext';
import type { Department, Role, UserRecord } from '../../types';
import { formatPlantDateTime, statusBadgeClass } from '../../utils/format';

const ROLES: Role[] = ['USER', 'ADMIN'];
const USER_DEPARTMENTS: Department[] = ['PRODUCTION', 'STORE', 'QUALITY'];

export const UsersPage: React.FC = () => {
  const { session } = useAuth();
  const [users, setUsers] = useState<UserRecord[]>([]);
  const [userSearch, setUserSearch] = useState('');
  const [deptFilter, setDeptFilter] = useState<string>('ALL');
  const [deleteUserTarget, setDeleteUserTarget] = useState<UserRecord | null>(null);
  const [banner, setBanner] = useState<{ ok: boolean; text: string } | null>(null);

  const [userModalOpen, setUserModalOpen] = useState(false);
  const [editUser, setEditUser] = useState<UserRecord | null>(null);
  const [username, setUsername] = useState('');
  const [fullName, setFullName] = useState('');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [role, setRole] = useState<Role>('USER');
  const [department, setDepartment] = useState<Department>('PRODUCTION');

  const loadUsers = async () => {
    try {
      setUsers(await authApi.getUsers());
    } catch (err) {
      setBanner({ ok: false, text: err instanceof ApiClientError ? err.message : 'Failed to load users' });
    }
  };

  useEffect(() => {
    loadUsers();
  }, []);

  const openCreateUser = () => {
    setEditUser(null);
    setUsername('');
    setFullName('');
    setEmail('');
    setPassword('');
    setRole('USER');
    setDepartment('PRODUCTION');
    setUserModalOpen(true);
  };

  const openEditUser = (u: UserRecord) => {
    setEditUser(u);
    setUsername(u.username);
    setFullName(u.fullName);
    setEmail(u.email);
    setPassword('');
    setRole(u.role);
    setDepartment(u.role === 'ADMIN' ? 'ALL' : u.department);
    setUserModalOpen(true);
  };

  const handleSaveUser = async (e: React.FormEvent) => {
    e.preventDefault();
    setBanner(null);
    const resolvedDept: Department = role === 'ADMIN' ? 'ALL' : department === 'ALL' ? 'PRODUCTION' : department;
    try {
      if (editUser) {
        await authApi.updateUser(editUser.id, {
          fullName: fullName.trim(),
          email: email.trim(),
          role,
          department: resolvedDept,
          password: password.trim() ? password : undefined,
        });
        setBanner({ ok: true, text: `Updated user ${editUser.username}.` });
      } else {
        await authApi.createUser({
          username: username.trim(),
          email: email.trim(),
          password,
          fullName: fullName.trim(),
          role,
          department: resolvedDept,
        });
        setBanner({ ok: true, text: `Created user ${username} (${role} / ${resolvedDept}).` });
      }
      setUserModalOpen(false);
      await loadUsers();
    } catch (err) {
      setBanner({ ok: false, text: err instanceof ApiClientError ? err.message : 'Failed to save user' });
    }
  };

  const handleToggleUser = async (u: UserRecord) => {
    try {
      await authApi.toggleUserStatus(u.id, !u.active);
      setBanner({ ok: true, text: `User ${u.username} ${!u.active ? 'activated' : 'deactivated'}.` });
      await loadUsers();
    } catch (err) {
      setBanner({ ok: false, text: err instanceof ApiClientError ? err.message : 'Status update failed' });
    }
  };

  const confirmDeleteUser = async () => {
    if (!deleteUserTarget) return;
    setBanner(null);
    try {
      await authApi.deleteUser(deleteUserTarget.id);
      setBanner({ ok: true, text: `Deleted user ${deleteUserTarget.username}.` });
      setDeleteUserTarget(null);
      await loadUsers();
    } catch (err) {
      setDeleteUserTarget(null);
      setBanner({ ok: false, text: err instanceof ApiClientError ? err.message : 'Delete failed' });
    }
  };

  const filteredUsers = users.filter((u) => {
    const q = userSearch.trim().toLowerCase();
    const matchesSearch =
      !q ||
      u.username.toLowerCase().includes(q) ||
      u.fullName.toLowerCase().includes(q) ||
      u.email.toLowerCase().includes(q);
    if (!matchesSearch) return false;
    if (deptFilter !== 'ALL' && u.department !== deptFilter) return false;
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
          <h3 className="card-title">Users ({filteredUsers.length})</h3>
          <button type="button" className="btn btn-primary btn-sm" onClick={openCreateUser}>
            <Plus size={14} /> Create New User
          </button>
        </div>

        <div className="filter-bar">
          <input
            type="text"
            className="filter-input"
            value={userSearch}
            onChange={(e) => setUserSearch(e.target.value)}
            placeholder="Filter users by Username, Full Name, or Email..."
          />
          <select
            className="filter-select"
            value={deptFilter}
            onChange={(e) => setDeptFilter(e.target.value)}
          >
            <option value="ALL">All Departments ({users.length})</option>
            <option value="PRODUCTION">PRODUCTION</option>
            <option value="STORE">STORE</option>
            <option value="QUALITY">QUALITY</option>
          </select>
        </div>

        <div className="table-wrap">
          <table>
            <thead>
              <tr>
                <th>Username</th>
                <th>Full Name</th>
                <th>Email</th>
                <th>Role</th>
                <th>Department</th>
                <th>Status</th>
                <th>Created</th>
                <th>Actions</th>
              </tr>
            </thead>
            <tbody>
              {filteredUsers.map((u) => (
                <tr key={u.id}>
                  <td className="mono"><strong>{u.username}</strong></td>
                  <td>{u.fullName}</td>
                  <td>{u.email}</td>
                  <td><span className={`badge ${u.role === 'ADMIN' ? 'badge-warning' : 'badge-info'}`}>{u.role}</span></td>
                  <td><span className="badge badge-neutral">{u.department}</span></td>
                  <td><span className={statusBadgeClass(u.active ? 'ACTIVE' : 'INACTIVE')}>{u.active ? 'ACTIVE' : 'INACTIVE'}</span></td>
                  <td>{formatPlantDateTime(u.createdAt)}</td>
                  <td>
                    <div className="btn-row">
                      <button type="button" className="btn btn-secondary btn-sm" onClick={() => openEditUser(u)}>
                        <Edit3 size={13} /> Edit
                      </button>
                      <button type="button" className="btn btn-secondary btn-sm" onClick={() => handleToggleUser(u)}>
                        <Power size={13} /> {u.active ? 'Deactivate' : 'Activate'}
                      </button>
                      {!(u.username.toLowerCase() === 'admin' || u.username.toLowerCase() === (session?.username || '').toLowerCase()) && (
                        <button type="button" className="btn btn-danger btn-sm" onClick={() => setDeleteUserTarget(u)}>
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

      {userModalOpen && (
        <div className="modal-backdrop">
          <div className="modal-card" style={{ maxWidth: 480 }}>
            <div className="modal-header">
              <h3 className="card-title">{editUser ? `Edit User: ${editUser.username}` : 'Create New User'}</h3>
              <button type="button" className="btn btn-secondary btn-sm" onClick={() => setUserModalOpen(false)}>Close</button>
            </div>
            <div className="modal-body">
              <form id="user-form" onSubmit={handleSaveUser} style={{ display: 'flex', flexDirection: 'column', gap: 12 }}>
                {!editUser && (
                  <div className="field">
                    <label>Username *</label>
                    <input required value={username} onChange={(e) => setUsername(e.target.value)} />
                  </div>
                )}
                <div className="field">
                  <label>Full Name *</label>
                  <input required value={fullName} onChange={(e) => setFullName(e.target.value)} />
                </div>
                <div className="field">
                  <label>Email *</label>
                  <input type="email" required value={email} onChange={(e) => setEmail(e.target.value)} />
                </div>
                <div className="field">
                  <label>{editUser ? 'New Password (optional, min 8 chars)' : 'Password (min 8 chars) *'}</label>
                  <input
                    type="password"
                    required={!editUser}
                    minLength={editUser && !password ? undefined : 8}
                    value={password}
                    onChange={(e) => setPassword(e.target.value)}
                    placeholder={editUser ? 'Leave blank to keep current password' : ''}
                  />
                </div>
                <div className="form-grid">
                  <div className="field">
                    <label>Role *</label>
                    <select
                      value={role}
                      onChange={(e) => {
                        const next = e.target.value as Role;
                        setRole(next);
                        setDepartment(next === 'ADMIN' ? 'ALL' : 'PRODUCTION');
                      }}
                    >
                      {ROLES.map((r) => (
                        <option key={r} value={r}>{r}</option>
                      ))}
                    </select>
                  </div>
                  <div className="field">
                    <label>Department *</label>
                    {role === 'ADMIN' ? (
                      <input disabled value="ALL (Store + Production + Quality)" />
                    ) : (
                      <select value={department} onChange={(e) => setDepartment(e.target.value as Department)}>
                        {USER_DEPARTMENTS.map((d) => (
                          <option key={d} value={d}>{d}</option>
                        ))}
                      </select>
                    )}
                  </div>
                </div>
              </form>
            </div>
            <div className="modal-footer">
              <button type="button" className="btn btn-secondary" onClick={() => setUserModalOpen(false)}>Cancel</button>
              <button type="submit" form="user-form" className="btn btn-primary">Save User</button>
            </div>
          </div>
        </div>
      )}

      {deleteUserTarget && (
        <div className="modal-backdrop">
          <div className="modal-card" style={{ maxWidth: 440 }}>
            <div className="modal-header">
              <h3 className="card-title">Delete User Account</h3>
              <button type="button" className="btn btn-secondary btn-sm" onClick={() => setDeleteUserTarget(null)}>Close</button>
            </div>
            <div className="modal-body">
              <p style={{ margin: 0, fontSize: 13.5, color: '#334155' }}>
                Are you sure you want to permanently delete user &ldquo;{deleteUserTarget.username}&rdquo;?
              </p>
            </div>
            <div className="modal-footer">
              <button type="button" className="btn btn-secondary" onClick={() => setDeleteUserTarget(null)}>Cancel</button>
              <button type="button" className="btn btn-danger" onClick={confirmDeleteUser}>
                <Trash2 size={14} /> Confirm Delete
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};
