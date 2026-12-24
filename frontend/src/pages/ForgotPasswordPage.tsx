import React, { useState } from 'react';
import { Link } from 'react-router-dom';
import { authApi } from '../api/endpoints';
import { formatErrorForUi } from '../api/errors';

export const ForgotPasswordPage: React.FC = () => {
  const [email, setEmail] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [sent, setSent] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    setSubmitting(true);
    try {
      await authApi.unlock({ email: email.trim() });
      setSent(true);
    } catch (err) {
      setError(formatErrorForUi(err));
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="auth-page">
      <div className="auth-card">
        <h1 style={{ margin: 0, fontSize: '1.45rem' }}>Reset password / Unlock</h1>
        <p className="muted small" style={{ margin: 0 }}>
          Enter your email. If an account exists, a single-use reset link valid for 15 minutes will be sent.
        </p>

        {sent && (
          <div className="alert alert-success">
            If that email is registered, a password reset link has been sent. Check your inbox (or MailHog at
            localhost:8025 in local demo).
          </div>
        )}
        {error && <div className="alert alert-error">{error}</div>}

        <form onSubmit={handleSubmit} className="stack">
          <div className="field">
            <label htmlFor="unlock-email">Email</label>
            <input
              id="unlock-email"
              type="email"
              className="input"
              required
              maxLength={254}
              value={email}
              onChange={(e) => setEmail(e.target.value)}
            />
          </div>
          <button type="submit" className="btn btn-primary" disabled={submitting}>
            {submitting ? 'Sending…' : 'Send reset link'}
          </button>
        </form>

        <div className="small">
          <Link to="/login">Back to sign in</Link>
        </div>
      </div>
    </div>
  );
};
