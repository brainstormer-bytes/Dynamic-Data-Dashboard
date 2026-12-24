import React, { useState } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router-dom';
import { normalizeApiError } from '../api/errors';
import { useAuth } from '../context/AuthContext';

export const LoginPage: React.FC = () => {
  const { login } = useAuth();
  const navigate = useNavigate();
  const [params] = useSearchParams();
  const reason = params.get('reason');

  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [isLocked, setIsLocked] = useState(false);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    setIsLocked(false);
    setSubmitting(true);
    try {
      await login({ email: email.trim(), password });
      navigate('/workspaces', { replace: true });
    } catch (err) {
      const apiErr = normalizeApiError(err);
      setError(
        apiErr.status === 429 && apiErr.retryAfterSeconds
          ? `${apiErr.message} Wait ${apiErr.retryAfterSeconds}s before retrying.`
          : apiErr.message,
      );
      if (apiErr.status === 403) setIsLocked(true);
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="auth-page">
      <div className="auth-card">
        <div className="brand" style={{ padding: 0 }}>
          <div className="brand-mark">A</div>
          <span>Axlero Analytics</span>
        </div>
        <div>
          <h1 style={{ margin: 0, fontSize: '1.45rem' }}>Sign in</h1>
          <p className="muted small" style={{ margin: '0.25rem 0 0' }}>
            Access your workspaces, dashboards, and metric queries.
          </p>
        </div>

        {reason === 'revoked' && (
          <div className="alert alert-warning">
            Your session was revoked for security reasons. Please sign in again.
          </div>
        )}
        {reason === 'expired' && (
          <div className="alert alert-info">Your session expired. Please sign in again.</div>
        )}
        {error && (
          <div className="alert alert-error">
            <span>{error}</span>
            {isLocked && (
              <Link to="/forgot-password" style={{ fontWeight: 600 }}>
                Unlock account via password reset
              </Link>
            )}
          </div>
        )}

        <form onSubmit={handleSubmit} className="stack">
          <div className="field">
            <label htmlFor="login-email">Email</label>
            <input
              id="login-email"
              type="email"
              className="input"
              required
              maxLength={254}
              autoComplete="email"
              value={email}
              onChange={(e) => setEmail(e.target.value)}
            />
          </div>
          <div className="field">
            <label htmlFor="login-password">Password</label>
            <input
              id="login-password"
              type="password"
              className="input"
              required
              autoComplete="current-password"
              value={password}
              onChange={(e) => setPassword(e.target.value)}
            />
          </div>
          <button type="submit" className="btn btn-primary" disabled={submitting}>
            {submitting ? 'Signing in…' : 'Sign in'}
          </button>
        </form>

        <div className="row-between small">
          <Link to="/forgot-password">Forgot password / Unlock</Link>
          <Link to="/register">Create account</Link>
        </div>
      </div>
    </div>
  );
};
