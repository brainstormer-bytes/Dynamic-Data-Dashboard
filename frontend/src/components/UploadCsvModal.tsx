import React, { useState } from 'react';
import { Upload, X } from 'lucide-react';
import { datasetsApi } from '../api/endpoints';
import { normalizeApiError } from '../api/errors';
import type { FieldError } from '../api/types';

interface UploadCsvModalProps {
  workspaceId: number;
  datasetKey: string;
  datasetLabel: string;
  onClose: () => void;
  onImported: (rowsImported: number) => void;
}

const SAMPLE_CSV = `region,product,amount,quantity,saleDate
North,Laptop,1250.50,2,2026-10-01
South,Phone,699.00,3,2026-10-02
East,Tablet,450.25,1,2026-10-05`;

export const UploadCsvModal: React.FC<UploadCsvModalProps> = ({
  workspaceId,
  datasetKey,
  datasetLabel,
  onClose,
  onImported,
}) => {
  const [file, setFile] = useState<File | null>(null);
  const [previewLines, setPreviewLines] = useState<string[]>([]);
  const [uploading, setUploading] = useState(false);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [rowErrors, setRowErrors] = useState<FieldError[]>([]);

  const handleFileChange = async (next: File | null) => {
    setFile(next);
    setErrorMsg(null);
    setRowErrors([]);
    if (!next) {
      setPreviewLines([]);
      return;
    }
    if (next.size > 2 * 1024 * 1024) {
      setErrorMsg('File size must not exceed 2 MB.');
      setPreviewLines([]);
      return;
    }
    try {
      const text = await next.text();
      setPreviewLines(text.split(/\r?\n/).filter(Boolean).slice(0, 6));
    } catch {
      setPreviewLines([]);
    }
  };

  const handleDownloadTemplate = () => {
    const blob = new Blob([SAMPLE_CSV], { type: 'text/csv;charset=utf-8;' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = `${datasetKey}-template.csv`;
    document.body.appendChild(a);
    a.click();
    a.remove();
    URL.revokeObjectURL(url);
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!file) {
      setErrorMsg('Please select a CSV file.');
      return;
    }
    setErrorMsg(null);
    setRowErrors([]);
    setUploading(true);
    try {
      const res = await datasetsApi.importCsv(workspaceId, datasetKey, file);
      onImported(res.rowsImported);
      onClose();
    } catch (err) {
      const apiErr = normalizeApiError(err);
      setErrorMsg(apiErr.message);
      setRowErrors(apiErr.fieldErrors);
    } finally {
      setUploading(false);
    }
  };

  return (
    <div className="modal-backdrop" role="dialog" aria-modal="true" aria-label="Upload CSV">
      <div className="modal" style={{ maxWidth: 640, maxHeight: '92vh', overflowY: 'auto' }}>
        <div className="row-between">
          <div>
            <h2 style={{ margin: 0, fontSize: '1.2rem' }}>Upload CSV to {datasetLabel}</h2>
            <p className="muted small" style={{ margin: '0.2rem 0 0' }}>
              Expected header: <code>region,product,amount,quantity,saleDate</code> (dates <code>YYYY-MM-DD</code>, max 10,000 rows / 2 MB).
            </p>
          </div>
          <button type="button" className="btn btn-ghost btn-sm" onClick={onClose} aria-label="Close">
            <X size={18} />
          </button>
        </div>

        <div className="alert alert-info small">
          <span>
            All rows are validated atomically before saving. Cells starting with <code>= + - @</code> are rejected to prevent formula injection.
          </span>
          <button
            type="button"
            className="btn btn-sm"
            style={{ alignSelf: 'flex-start', marginTop: '0.25rem' }}
            onClick={handleDownloadTemplate}
          >
            Download sample CSV
          </button>
        </div>

        {errorMsg && (
          <div className="alert alert-error">
            <strong>{errorMsg}</strong>
            {rowErrors.length > 0 && (
              <ul style={{ margin: '0.35rem 0 0', paddingLeft: '1.25rem', maxHeight: 160, overflowY: 'auto' }}>
                {rowErrors.map((fe, idx) => (
                  <li key={idx} className="small">
                    <strong>{fe.field}:</strong> {fe.message}
                  </li>
                ))}
              </ul>
            )}
          </div>
        )}

        <form onSubmit={handleSubmit} className="stack">
          <div className="field">
            <label htmlFor="csv-file">CSV file</label>
            <input
              id="csv-file"
              type="file"
              accept=".csv,text/csv"
              className="input"
              onChange={(e) => handleFileChange(e.target.files?.[0] ?? null)}
            />
          </div>

          {previewLines.length > 0 && (
            <div className="card" style={{ background: 'var(--surface-subtle)', padding: '0.75rem' }}>
              <div className="small" style={{ fontWeight: 600, marginBottom: '0.35rem' }}>
                File preview (first {previewLines.length} lines)
              </div>
              <pre
                className="small"
                style={{ margin: 0, overflowX: 'auto', fontFamily: 'monospace', whiteSpace: 'pre' }}
              >
                {previewLines.join('\n')}
              </pre>
            </div>
          )}

          <div className="row" style={{ justifyContent: 'flex-end', paddingTop: '0.4rem' }}>
            <button type="button" className="btn" onClick={onClose}>
              Cancel
            </button>
            <button type="submit" className="btn btn-primary" disabled={uploading || !file}>
              <Upload size={15} />
              {uploading ? 'Uploading…' : 'Upload CSV'}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
};
