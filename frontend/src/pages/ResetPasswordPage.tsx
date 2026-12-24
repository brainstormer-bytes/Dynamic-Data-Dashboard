import React, { useMemo, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { authApi } from '../api/endpoints';
import { normalizeApiError } from '../api/errors';
import { useToast } from '../context/ToastContext';
import { PASSWORD_REGEX } from '../utils/queryValidator';

function readInitialToken(): string {
  // Prefer fragment (#token=...) to keep token out of server logs / Referer headers, fallback to ?token=
  const hash = window.location.hash.replace(/^#/, '');
  const hashParams = new URLSearchParams(hash);
  const fromHash = hashParams.get('token');
  if (fromHash) return fromHash;
  const searchParams = new URLSearchParams(window.location.search);
  return searchParams.get('token') ?? '';
}

export const ResetPasswordPage: React.FC = () => {
  const navigate = useNavigate();
  const { notify } = useToast();
  const initialToken = useMemo(readInitialToken, []);

  const [token, setToken] = useState(initialToken);
  const [newPassword, setNewPassword] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    const localErrors: Record<string, string> = {};
    if (!token.trim()) localErrors.token = 'Reset token is required.';
    if (!PASSWORD_REGEX.test(newPassword)) {
      localErrors.newPassword = 'At least 8 chars with uppercase, lowercase, number, and special character.';
    }
    setFieldErrors(localErrors);
    if (Object.keys(localErrors).length > 0) return;

    setSubmitting(true);
    try {
      await authApi.resetPassword({ token: token.trim(), newPassword });
      notify('Password updated. You can now sign in.', 'success');
      navigate('/login');
    } catch (err) {
      const apiErr = normalizeApiError(err);
      setError(apiErr.message);
      setFieldErrors(apiErr.fieldErrorMap());
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="auth-page">
      <div className="auth-card">
        <h1 style={{ margin: 0, fontSize: '1.45rem' }}>Set new password</h1>
        <p className="muted small" style={{ margin: 0 }}>
          Enter your reset token and choose a strong new password.
        </p>

        {error && <div className="alert alert-error">{error}</div>}

        <form onSubmit={handleSubmit} className="stack">
          <div className="field">
            <label htmlFor="reset-token">Reset token</label>
            <input
              id="reset-token"
              className="input"
              required
              value={token}
              onChange={(e) => setToken(e.target.value)}
            />
            {fieldErrors.token && <span className="field-error">{fieldErrors.token}</span>}
          </div>
          <div className="field">
            <label htmlFor="reset-password">New password</label>
            <input
              id="reset-password"
              type="password"
              className="input"
              required
              value={newPassword}
              onChange={(e) => setNewPassword(e.target.value)}
            />
            {fieldErrors.newPassword && <span className="field-error">{fieldErrors.newPassword}</span>}
          </div>
          <button type="submit" className="btn btn-primary" disabled={submitting}>
            {submitting ? 'Updating…' : 'Update password'}
          </button>
        </form>

        <div className="small">
          <Link to="/login">Back to sign in</Link>
        </div>
      </div>
    </div>
  );
};
