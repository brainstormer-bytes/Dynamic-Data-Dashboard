import React, { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { normalizeApiError } from '../api/errors';
import { useAuth } from '../context/AuthContext';
import { useToast } from '../context/ToastContext';
import { PASSWORD_REGEX } from '../utils/queryValidator';

export const RegisterPage: React.FC = () => {
  const { register } = useAuth();
  const { notify } = useToast();
  const navigate = useNavigate();

  const [displayName, setDisplayName] = useState('');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    const localErrors: Record<string, string> = {};
    if (!displayName.trim()) localErrors.displayName = 'Display name is required.';
    if (!PASSWORD_REGEX.test(password)) {
      localErrors.password = 'At least 8 chars with uppercase, lowercase, number, and special character.';
    }
    setFieldErrors(localErrors);
    if (Object.keys(localErrors).length > 0) return;

    setSubmitting(true);
    try {
      await register({ displayName: displayName.trim(), email: email.trim(), password });
      notify('Account created! Please sign in.', 'success');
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
        <div className="brand" style={{ padding: 0 }}>
          <div className="brand-mark">A</div>
          <span>Axlero Analytics</span>
        </div>
        <div>
          <h1 style={{ margin: 0, fontSize: '1.45rem' }}>Create account</h1>
          <p className="muted small" style={{ margin: '0.25rem 0 0' }}>
            Under the demo profile, new accounts automatically join the sample workspace.
          </p>
        </div>

        {error && <div className="alert alert-error">{error}</div>}

        <form onSubmit={handleSubmit} className="stack">
          <div className="field">
            <label htmlFor="reg-name">Display name</label>
            <input
              id="reg-name"
              className="input"
              required
              maxLength={100}
              value={displayName}
              onChange={(e) => setDisplayName(e.target.value)}
            />
            {fieldErrors.displayName && <span className="field-error">{fieldErrors.displayName}</span>}
          </div>
          <div className="field">
            <label htmlFor="reg-email">Email</label>
            <input
              id="reg-email"
              type="email"
              className="input"
              required
              maxLength={254}
              value={email}
              onChange={(e) => setEmail(e.target.value)}
            />
            {fieldErrors.email && <span className="field-error">{fieldErrors.email}</span>}
          </div>
          <div className="field">
            <label htmlFor="reg-password">Password</label>
            <input
              id="reg-password"
              type="password"
              className="input"
              required
              value={password}
              onChange={(e) => setPassword(e.target.value)}
            />
            <span className="field-hint">8+ chars, uppercase, lowercase, number, and symbol.</span>
            {fieldErrors.password && <span className="field-error">{fieldErrors.password}</span>}
          </div>
          <button type="submit" className="btn btn-primary" disabled={submitting}>
            {submitting ? 'Creating account…' : 'Create account'}
          </button>
        </form>

        <div className="small muted">
          Already have an account? <Link to="/login">Sign in</Link>
        </div>
      </div>
    </div>
  );
};
