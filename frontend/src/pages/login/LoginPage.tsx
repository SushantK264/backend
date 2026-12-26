import React, { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { AlertCircle, ArrowRight, Lock } from 'lucide-react';
import { useAuth } from '../../context/AuthContext';
import { ApiClientError } from '../../api/client';
import { getDefaultRouteForSession } from '../../config/routes';

export const LoginPage: React.FC = () => {
  const { login } = useAuth();
  const navigate = useNavigate();
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    setLoading(true);
    try {
      const session = await login(username.trim(), password);
      navigate(getDefaultRouteForSession(session), { replace: true });
    } catch (err) {
      setError(err instanceof ApiClientError ? err.message : 'Invalid username or password');
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="login-wrapper">
      <div className="login-box">
        <div style={{ display: 'flex', alignItems: 'center', gap: 14, marginBottom: 24 }}>
          <div
            style={{
              width: 48,
              height: 48,
              borderRadius: 12,
              background: '#f0f9ff',
              border: '1px solid #bae6fd',
              display: 'flex',
              alignItems: 'center',
              justifyContent: 'center',
              flexShrink: 0,
              boxShadow: '0 2px 8px rgba(2, 132, 199, 0.12)',
            }}
          >
            <img src="/company-logo.png" alt="UNI-TECH Logo" style={{ width: 34, height: 34, objectFit: 'contain' }} />
          </div>
          <div>
            <div style={{ fontSize: 10.5, fontWeight: 700, letterSpacing: '0.09em', color: '#0284c7', textTransform: 'uppercase' }}>
              UNI-TECH Automation Pvt.Ltd
            </div>
            <h1 style={{ margin: '2px 0 0', fontSize: 21.5, fontWeight: 800, color: '#091729', letterSpacing: '-0.02em' }}>
              Child Part Traceability
            </h1>
          </div>
        </div>

        {error && (
          <div className="alert alert-danger">
            <AlertCircle size={17} style={{ flexShrink: 0 }} />
            <span>{error}</span>
          </div>
        )}

        <form onSubmit={handleSubmit} style={{ display: 'flex', flexDirection: 'column', gap: 14 }}>
          <div className="field">
            <label>Username</label>
            <input
              type="text"
              required
              autoFocus
              value={username}
              onChange={(e) => setUsername(e.target.value)}
              placeholder="e.g. admin, store1, prod1, qa1"
            />
          </div>

          <div className="field">
            <label>Password</label>
            <input
              type="password"
              required
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              placeholder="Enter password"
            />
          </div>

          <button type="submit" className="btn btn-primary" disabled={loading} style={{ marginTop: 6, width: '100%', padding: '11px 16px' }}>
            <Lock size={15} />
            <span>{loading ? 'Signing in...' : 'Sign In'}</span>
            {!loading && <ArrowRight size={15} />}
          </button>
        </form>
      </div>
    </div>
  );
};
